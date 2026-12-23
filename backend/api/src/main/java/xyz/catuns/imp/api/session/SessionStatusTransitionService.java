package xyz.catuns.imp.api.session;

import io.micrometer.core.instrument.MeterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.client.entity.Client;
import xyz.catuns.imp.api.client.repository.ClientRepository;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.entity.ProcessStatus;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.session.dto.InterviewSessionResponse;
import xyz.catuns.imp.api.session.entity.*;
import xyz.catuns.imp.api.session.event.SessionStatusChangedEvent;
import xyz.catuns.imp.api.session.exception.InvalidTransitionException;
import xyz.catuns.imp.api.session.mapper.InterviewSessionMapper;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.session.repository.StatusHistoryRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SessionStatusTransitionService {

    // State machine: fromStatus → { toStatus → roles permitted }
    private static final Map<SessionStatus, Map<SessionStatus, Set<UserRole>>> ALLOWED_TRANSITIONS;

    static {
        ALLOWED_TRANSITIONS = new EnumMap<>(SessionStatus.class);

        Map<SessionStatus, Set<UserRole>> fromScheduled = new EnumMap<>(SessionStatus.class);
        fromScheduled.put(SessionStatus.IN_REVIEW, Set.of(UserRole.SUPPORTER));
        fromScheduled.put(SessionStatus.CANCELLED, Set.of(UserRole.MARKETER, UserRole.ADMIN));
        // Applied by InterviewSessionService.reschedule, which books the replacement session in the
        // same transaction.
        fromScheduled.put(SessionStatus.RESCHEDULED, Set.of(UserRole.MARKETER, UserRole.ADMIN));
        ALLOWED_TRANSITIONS.put(SessionStatus.SCHEDULED, fromScheduled);
        // NO_SHOW is treated like SCHEDULED: same outgoing transitions/roles.
        ALLOWED_TRANSITIONS.put(SessionStatus.NO_SHOW, fromScheduled);
        // RESCHEDULED is treated like SCHEDULED: same outgoing transitions/roles, but (unlike
        // SCHEDULED) it is not picked up by SessionAutoTransitionJob's overdue query, so it
        // never auto-transitions to IN_REVIEW on its own.
        ALLOWED_TRANSITIONS.put(SessionStatus.RESCHEDULED, fromScheduled);

        Map<SessionStatus, Set<UserRole>> fromInReview = new EnumMap<>(SessionStatus.class);
        fromInReview.put(SessionStatus.PASSED,   Set.of(UserRole.SUPPORTER, UserRole.MARKETER));
        fromInReview.put(SessionStatus.REJECTED,  Set.of(UserRole.SUPPORTER, UserRole.MARKETER));
        fromInReview.put(SessionStatus.NO_SHOW,   Set.of(UserRole.SUPPORTER, UserRole.MARKETER));
        fromInReview.put(SessionStatus.CANCELLED, Set.of(UserRole.MARKETER, UserRole.ADMIN));
        ALLOWED_TRANSITIONS.put(SessionStatus.IN_REVIEW, fromInReview);
    }

    private final InterviewSessionRepository sessionRepository;
    private final StatusHistoryRepository statusHistoryRepository;
    private final InterviewSessionMapper sessionMapper;
    private final UserRepository userRepository;
    private final SessionStatusEventPublisher eventPublisher;
    private final InterviewProcessRepository processRepository;
    private final ClientRepository clientRepository;
    private final MeterRegistry meterRegistry;

    @PreAuthorize("isAuthenticated()")
    @Transactional
    public InterviewSessionResponse transition(UUID sessionId, SessionStatus targetStatus, Authentication authentication) {
        UUID actorId = resolveUserId(authentication.getName());
        Set<UserRole> actorRoles = resolveRoles(authentication);

        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));

        validateTransition(session.getStatus(), targetStatus, actorRoles);
        return applyTransition(session, targetStatus, actorId, ChangeSource.MANUAL);
    }

    @Transactional
    public InterviewSessionResponse transitionByJob(UUID sessionId, SessionStatus targetStatus, UUID systemActorId) {
        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));

        SessionStatus fromStatus = session.getStatus();
        Map<SessionStatus, Set<UserRole>> targets = ALLOWED_TRANSITIONS.get(fromStatus);
        if (targets == null || !targets.containsKey(targetStatus)) {
            recordTransitionError(fromStatus, targetStatus);
            throw new InvalidTransitionException(fromStatus, targetStatus);
        }

        return applyTransition(session, targetStatus, systemActorId, ChangeSource.BACKGROUND_JOB);
    }

    private void validateTransition(SessionStatus from, SessionStatus to, Set<UserRole> roles) {
        Map<SessionStatus, Set<UserRole>> targets = ALLOWED_TRANSITIONS.get(from);
        if (targets == null || !targets.containsKey(to)) {
            recordTransitionError(from, to);
            throw new InvalidTransitionException(from, to);
        }
        Set<UserRole> allowedRoles = targets.get(to);
        if (roles.stream().noneMatch(allowedRoles::contains)) {
            recordTransitionError(from, to);
            throw new AccessDeniedException(
                    "Roles " + roles + " are not permitted to transition from " + from + " to " + to);
        }
    }

    private void recordTransitionError(SessionStatus from, SessionStatus to) {
        meterRegistry.counter("session.status.transition.errors",
                "from", from.name(), "to", to.name()
        ).increment();
    }

    private InterviewSessionResponse applyTransition(InterviewSession session, SessionStatus toStatus,
                                                      UUID actorId, ChangeSource changeSource) {
        SessionStatus fromStatus = session.getStatus();

        session.setStatus(toStatus);
        session.setStatusChangedAt(Instant.now());
        session.setStatusChangedBy(actorId);
        sessionRepository.save(session);

        StatusHistory history = new StatusHistory();
        history.setSessionId(session.getId());
        history.setFromStatus(fromStatus);
        history.setToStatus(toStatus);
        history.setChangedBy(actorId);
        history.setChangeSource(changeSource);
        statusHistoryRepository.save(history);

        meterRegistry.counter("session.status.transitions",
                "from", fromStatus.name(), "to", toStatus.name(), "source", changeSource.name()
        ).increment();

        cascadeProcessStatus(session.getProcessId(), toStatus);

        eventPublisher.publish(new SessionStatusChangedEvent(
                session.getId(),
                session.getProcessId(),
                fromStatus,
                toStatus,
                history.getChangedAt() != null ? history.getChangedAt() : Instant.now(),
                changeSource
        ));

        InterviewProcess process = processRepository.findById(session.getProcessId()).orElse(null);
        String candidateName = process != null
                ? userRepository.findById(process.getCandidateId()).map(User::getName).orElse(null) : null;
        String clientName = process != null
                ? clientRepository.findById(process.getClientId()).map(Client::getName).orElse(null) : null;
        String technology = process != null ? process.getTechnology() : null;
        String supporterName = session.getSupporterId() != null
                ? userRepository.findById(session.getSupporterId()).map(User::getName).orElse(null) : null;
        return sessionMapper.toResponse(session, candidateName, clientName,
                process != null ? process.getClientId() : null, technology, supporterName);
    }

    private void cascadeProcessStatus(UUID processId, SessionStatus toStatus) {
        ProcessStatus targetProcessStatus = switch (toStatus) {
            case PASSED -> ProcessStatus.COMPLETED;
            case REJECTED -> ProcessStatus.WITHDRAWN;
            default -> null;
        };
        if (targetProcessStatus == null) {
            return;
        }

        InterviewProcess process = processRepository.findById(processId).orElse(null);
        if (process == null || process.getStatus() == ProcessStatus.CANCELLED) {
            return;
        }

        process.setStatus(targetProcessStatus);
        process.setClosedAt(Instant.now());
        processRepository.save(process);
    }

    private UUID resolveUserId(String email) {
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    /**
     * The caller's user roles: any one that may make a transition allows it. Spring Security 7 also
     * grants factor authorities (FACTOR_BEARER), and an API key grants ROLE_AI_AGENT, which is not a
     * user role; both are left out.
     */
    private Set<UserRole> resolveRoles(Authentication authentication) {
        Set<UserRole> roles = EnumSet.noneOf(UserRole.class);
        for (UserRole role : UserRole.values()) {
            if (authentication.getAuthorities().stream().anyMatch(a -> role.authority().equals(a.getAuthority()))) {
                roles.add(role);
            }
        }
        if (roles.isEmpty()) {
            throw new AccessDeniedException("No role assigned");
        }
        return roles;
    }
}
