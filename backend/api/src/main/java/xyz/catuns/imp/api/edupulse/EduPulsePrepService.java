package xyz.catuns.imp.api.edupulse;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.question.PrepSessions;
import xyz.catuns.imp.api.question.entity.SessionQuestion;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.entity.SessionStatus;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
class EduPulsePrepService {

    private static final Set<SessionStatus> UPCOMING = EnumSet.of(SessionStatus.SCHEDULED, SessionStatus.RESCHEDULED);

    private final UserRepository users;
    private final InterviewProcessRepository processes;
    private final InterviewSessionRepository sessions;
    private final SessionQuestionRepository questions;
    private final PrepSessions prepSessions;

    /**
     * The prep of each of the candidate's upcoming interviews, the soonest first, each question once. The prep of
     * one interview is what {@code GET /sessions/:id/prep} shows. Read from IMS's own tables, so it needs no bank.
     */
    @Transactional(readOnly = true)
    public List<UUID> prep(String issuer, String subject) {
        User candidate = users.findByIdpIssuerAndIdpSubject(issuer, subject)
                .filter(user -> user.isActive() && user.hasRole(UserRole.CANDIDATE))
                .orElseThrow(() -> new NotFoundException("This account is not linked to a candidate"));
        List<UUID> processIds = processes.findByCandidateId(candidate.getId()).stream().map(InterviewProcess::getId).toList();
        List<InterviewSession> upcoming = sessions.findByProcessIdIn(processIds).stream()
                .filter(session -> UPCOMING.contains(session.getStatus()))
                .sorted(PrepSessions.EARLIEST_FIRST)
                .toList();

        Set<UUID> ordered = new LinkedHashSet<>();
        for (InterviewSession session : upcoming) {
            Map<UUID, Integer> rank = new HashMap<>();
            prepSessions.sameClientAndRound(session).forEach(s -> rank.put(s.getId(), rank.size()));
            questions.findBySessionIdIn(rank.keySet()).stream()
                    .sorted(Comparator.comparingInt(SessionQuestion::getDisplayOrder)
                            .thenComparing(q -> rank.get(q.getSessionId())))
                    .forEach(question -> ordered.add(question.getQuestionId()));
        }
        return List.copyOf(ordered);
    }
}
