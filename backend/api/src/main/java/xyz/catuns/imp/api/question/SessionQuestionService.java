package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import xyz.catuns.imp.api.config.CacheConfig;
import xyz.catuns.imp.api.question.dto.LinkQuestionRequest;
import xyz.catuns.imp.api.question.dto.ReorderQuestionsRequest;
import xyz.catuns.imp.api.question.dto.SessionQuestionResponse;
import xyz.catuns.imp.api.question.entity.SessionQuestion;
import xyz.catuns.imp.api.question.repository.SessionQuestionRepository;
import xyz.catuns.imp.api.questionbank.dto.BankQuestion;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.User;
import xyz.catuns.imp.api.user.repository.UserRepository;
import xyz.catuns.spring.base.exception.controller.BadRequestException;
import xyz.catuns.spring.base.exception.controller.ConflictException;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A session's questions: links from the session to question bank IDs, with the session's notes
 * and order. The text and tags come from the bank. New questions reach a session through
 * question proposals ({@code proposal} package); this service links existing ones.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SessionQuestionService {

    private final SessionQuestionRepository sessionQuestionRepository;
    private final InterviewSessionRepository sessionRepository;
    private final UserRepository userRepository;
    private final BankQuestionService bank;

    // No @PreAuthorize before: unrestricted to any authenticated principal via the global
    // anyRequest().authenticated() rule, which already includes ROLE_AI_AGENT. Made explicit here
    // so that intent isn't lost if this method is ever tightened later.
    @PreAuthorize("isAuthenticated()")
    @Cacheable(value = CacheConfig.QUESTIONS_BY_SESSION, key = "#sessionId")
    public List<SessionQuestionResponse> listBySession(UUID sessionId) {
        sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        List<SessionQuestion> links = sessionQuestionRepository.findBySessionIdOrderByDisplayOrder(sessionId);
        Map<UUID, BankQuestion> fromBank = bank.byId(links.stream().map(SessionQuestion::getQuestionId).toList());
        // ArrayList, not an immutable list: the Redis serializer records the concrete type and must
        // be able to instantiate it on read.
        return new ArrayList<>(links.stream()
                .map(sq -> toResponse(sq, fromBank.get(sq.getQuestionId())))
                .toList());
    }

    // ROLE_AI_AGENT is unscoped here, unlike SUPPORTER — deliberately not inheriting the
    // isAssignedSupporter restriction, per the agent-writes design decision.
    @PreAuthorize("hasRole('ADMIN') or hasRole('AI_AGENT') " +
            "or (hasRole('SUPPORTER') and @sessionQuestionService.isAssignedSupporter(#sessionId, authentication.name))")
    @Transactional
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, key = "#sessionId")
    public SessionQuestionResponse link(UUID sessionId, LinkQuestionRequest request) {
        sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        BankQuestion question = bank.requireActive(request.questionId());
        return toResponse(saveLink(sessionId, question.id(), request.displayOrder(), request.notes()), question);
    }

    @PreAuthorize("hasRole('ADMIN') or (hasRole('SUPPORTER') and @sessionQuestionService.isAssignedSupporter(#sessionId, authentication.name))")
    @Transactional
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, key = "#sessionId")
    public void unlink(UUID sessionId, UUID questionId) {
        SessionQuestion sq = sessionQuestionRepository.findBySessionIdAndQuestionId(sessionId, questionId)
                .orElseThrow(() -> new NotFoundException("Link not found"));
        sessionQuestionRepository.delete(sq);
    }

    /**
     * Numbers the session's questions from 1 in the given order. Linked questions the request leaves
     * out (say, one approved since the caller loaded the list) follow, in their current order.
     */
    @PreAuthorize("hasRole('ADMIN') or (hasRole('SUPPORTER') and @sessionQuestionService.isAssignedSupporter(#sessionId, authentication.name))")
    @Transactional
    @CacheEvict(value = CacheConfig.QUESTIONS_BY_SESSION, key = "#sessionId")
    public void reorder(UUID sessionId, ReorderQuestionsRequest request) {
        sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        Map<UUID, SessionQuestion> remaining = new LinkedHashMap<>();
        sessionQuestionRepository.findBySessionIdOrderByDisplayOrder(sessionId)
                .forEach(sq -> remaining.put(sq.getQuestionId(), sq));
        if (request.questionIds().stream().distinct().count() != request.questionIds().size()) {
            throw new BadRequestException("questionIds must not repeat a question");
        }

        List<SessionQuestion> ordered = new ArrayList<>(remaining.size());
        for (UUID questionId : request.questionIds()) {
            SessionQuestion sq = remaining.remove(questionId);
            if (sq == null) {
                throw new NotFoundException("Question is not linked to this session");
            }
            ordered.add(sq);
        }
        ordered.addAll(remaining.values());
        for (int i = 0; i < ordered.size(); i++) {
            ordered.get(i).setDisplayOrder(i + 1);
        }
        sessionQuestionRepository.saveAll(ordered);
    }

    public boolean isAssignedSupporter(UUID sessionId, String email) {
        UUID userId = resolveUserId(email);
        return sessionRepository.findById(sessionId)
                .map(s -> userId.equals(s.getSupporterId()))
                .orElse(false);
    }

    private SessionQuestion saveLink(UUID sessionId, UUID questionId, Integer displayOrder, String notes) {
        if (sessionQuestionRepository.existsBySessionIdAndQuestionId(sessionId, questionId)) {
            throw new ConflictException("Question already linked to this session");
        }
        SessionQuestion sq = new SessionQuestion();
        sq.setSessionId(sessionId);
        sq.setQuestionId(questionId);
        sq.setDisplayOrder(displayOrder != null ? displayOrder : 0);
        sq.setNotes(notes);
        return sessionQuestionRepository.save(sq);
    }

    private SessionQuestionResponse toResponse(SessionQuestion sq, BankQuestion question) {
        return new SessionQuestionResponse(
                sq.getId(), sq.getSessionId(), sq.getQuestionId(),
                sq.getDisplayOrder(), sq.getNotes(), sq.getCreatedAt(),
                question != null ? BankQuestionService.topic(question.tags()) : null,
                question != null ? question.body() : null);
    }

    private UUID resolveUserId(String email) {
        return userRepository.findByEmail(email)
                .map(User::getId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}
