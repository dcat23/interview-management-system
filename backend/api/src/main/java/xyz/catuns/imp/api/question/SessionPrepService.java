package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.question.dto.SessionPrepResponse;
import xyz.catuns.imp.api.question.dto.SessionQuestionResponse;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.imp.api.user.entity.UserRole;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * What a session's people may read of its questions, and the prep view.
 * <p>
 * Staff (admin, marketer, supporter, reviewer, AI agent) read any session, notes included.
 * A candidate reads only the sessions of their own processes, and never the notes: they are the
 * supporters' annotations. Both reads go through {@link SessionQuestionService#listBySession},
 * whose per-session cache keeps the text when the question bank is down.
 */
@Service
@RequiredArgsConstructor
public class SessionPrepService {

    private static final String VIEWER = "hasAnyRole('ADMIN','MARKETER','SUPPORTER','REVIEWER','AI_AGENT') "
            + "or (hasRole('CANDIDATE') and @interviewSessionService.isCandidateOwnerOfSession(#sessionId, authentication.name))";

    private static final Set<String> SEES_NOTES = Set.of(UserRole.ADMIN.authority(), UserRole.MARKETER.authority(),
            UserRole.SUPPORTER.authority(), UserRole.REVIEWER.authority(), "ROLE_AI_AGENT");

    private final SessionQuestionService sessionQuestionService;
    private final InterviewSessionRepository sessionRepository;
    private final InterviewProcessRepository processRepository;

    /** The session's questions in display order; without notes for a candidate. */
    @PreAuthorize(VIEWER)
    public List<SessionQuestionResponse> sessionQuestions(UUID sessionId, Authentication authentication) {
        List<SessionQuestionResponse> questions = sessionQuestionService.listBySession(sessionId);
        if (seesNotes(authentication)) {
            return questions;
        }
        return questions.stream()
                .map(q -> new SessionQuestionResponse(q.id(), q.sessionId(), q.questionId(), q.displayOrder(),
                        null, q.createdAt(), q.topic(), q.body()))
                .toList();
    }

    /**
     * Prep for a session: the questions of every session with the same client and round, this one
     * included, each once, by the lowest display order it was asked at (then by the earliest
     * session). Questions the bank no longer has are left out.
     */
    @PreAuthorize(VIEWER)
    public SessionPrepResponse prep(UUID sessionId, Authentication authentication) {
        InterviewSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new NotFoundException("Session not found"));
        UUID clientId = processRepository.findById(session.getProcessId())
                .map(InterviewProcess::getClientId)
                .orElseThrow(() -> new NotFoundException("Process not found"));
        String round = normalizeRound(session.getRound());
        List<InterviewSession> sessions = sessionRepository.findByClientId(clientId).stream()
                .filter(s -> round.equals(normalizeRound(s.getRound())))
                .sorted(Comparator.comparing(InterviewSession::getScheduledAt, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(InterviewSession::getId))
                .toList();

        record Asked(SessionQuestionResponse question, int sessionRank) {
        }
        List<Asked> asked = new ArrayList<>();
        for (int i = 0; i < sessions.size(); i++) {
            for (SessionQuestionResponse q : sessionQuestionService.listBySession(sessions.get(i).getId())) {
                if (q.body() != null) {
                    asked.add(new Asked(q, i));
                }
            }
        }
        asked.sort(Comparator.comparingInt((Asked a) -> a.question().displayOrder()).thenComparingInt(Asked::sessionRank));

        boolean notes = seesNotes(authentication);
        Map<UUID, Entry> byQuestion = new LinkedHashMap<>();
        for (Asked a : asked) {
            SessionQuestionResponse q = a.question();
            Entry entry = byQuestion.computeIfAbsent(q.questionId(), id -> new Entry(q));
            entry.timesAsked++;
            if (notes && q.notes() != null && !q.notes().isBlank()) {
                entry.notes.add(q.notes().trim());
            }
        }
        List<SessionPrepResponse.Question> questions = byQuestion.values().stream()
                .map(e -> new SessionPrepResponse.Question(e.first.questionId(), e.first.topic(), e.first.body(),
                        e.first.displayOrder(), e.timesAsked, notes ? List.copyOf(e.notes) : null))
                .toList();
        return new SessionPrepResponse(sessionId, clientId, session.getRound(), sessions.size(), questions);
    }

    /** "2nd  Round " and "2nd round" are the same round. */
    static String normalizeRound(String round) {
        return round == null ? "" : round.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static boolean seesNotes(Authentication authentication) {
        return authentication.getAuthorities().stream().map(GrantedAuthority::getAuthority).anyMatch(SEES_NOTES::contains);
    }

    private static final class Entry {
        final SessionQuestionResponse first;
        final List<String> notes = new ArrayList<>();
        int timesAsked;

        Entry(SessionQuestionResponse first) {
            this.first = first;
        }
    }
}
