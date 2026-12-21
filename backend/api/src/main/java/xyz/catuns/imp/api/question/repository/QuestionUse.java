package xyz.catuns.imp.api.question.repository;

import java.util.UUID;

/** A question asked in a session: the session's client (through its process) and round. */
public record QuestionUse(UUID questionId, UUID clientId, String round) {
}
