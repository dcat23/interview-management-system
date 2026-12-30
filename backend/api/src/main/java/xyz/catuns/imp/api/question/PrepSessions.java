package xyz.catuns.imp.api.question;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import xyz.catuns.imp.api.process.entity.InterviewProcess;
import xyz.catuns.imp.api.process.repository.InterviewProcessRepository;
import xyz.catuns.imp.api.session.entity.InterviewSession;
import xyz.catuns.imp.api.session.repository.InterviewSessionRepository;
import xyz.catuns.spring.base.exception.controller.NotFoundException;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Which sessions' questions prepare for a session. Checks no access: callers do. */
@Component
@RequiredArgsConstructor
public class PrepSessions {

    public static final Comparator<InterviewSession> EARLIEST_FIRST =
            Comparator.comparing(InterviewSession::getScheduledAt, Comparator.nullsLast(Comparator.naturalOrder()))
                    .thenComparing(InterviewSession::getId);

    private final InterviewSessionRepository sessionRepository;
    private final InterviewProcessRepository processRepository;

    public UUID clientId(InterviewSession session) {
        return processRepository.findById(session.getProcessId())
                .map(InterviewProcess::getClientId)
                .orElseThrow(() -> new NotFoundException("Process not found"));
    }

    /** Every session with the same client and round, this one included, the earliest first. */
    public List<InterviewSession> sameClientAndRound(InterviewSession session) {
        String round = normalizeRound(session.getRound());
        return sessionRepository.findByClientId(clientId(session)).stream()
                .filter(s -> round.equals(normalizeRound(s.getRound())))
                .sorted(EARLIEST_FIRST)
                .toList();
    }

    /** "2nd  Round " and "2nd round" are the same round. */
    static String normalizeRound(String round) {
        return round == null ? "" : round.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }
}
