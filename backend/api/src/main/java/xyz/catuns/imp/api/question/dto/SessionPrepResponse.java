package xyz.catuns.imp.api.question.dto;

import java.util.List;
import java.util.UUID;

/**
 * Prep for a session: the questions asked in every session with the same client and round
 * (round compared ignoring case and spacing), each once.
 *
 * @param sessions how many sessions matched, the requested one included
 */
public record SessionPrepResponse(UUID sessionId, UUID clientId, String round, int sessions,
                                  List<Question> questions) {

    /**
     * @param displayOrder the lowest order it was asked at; the list is sorted by it
     * @param timesAsked   in how many of the matched sessions
     * @param notes        the supporters' notes from those sessions; null for candidates
     */
    public record Question(UUID questionId, String topic, String body, int displayOrder, int timesAsked,
                           List<String> notes) {
    }
}
