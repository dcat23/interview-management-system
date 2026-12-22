package xyz.catuns.imp.api.proposal.dto;

import java.util.List;
import java.util.UUID;

/**
 * The review list's line for one uploaded row: what was found and what IMS proposes doing.
 *
 * @param index             the row's position in the upload, from 0
 * @param tags              the tags a proposal would carry (the session's technology when none were given)
 * @param questionId        for {@code LINK} and {@code ALREADY_LINKED}: the question with the same text
 * @param pendingProposalId for {@code ALREADY_PENDING}: the proposal already waiting
 * @param duplicateOfRow    for {@code DUPLICATE}: the earlier row with the same text
 * @param error             for {@code INVALID}: why
 */
public record BulkCheckRow(
        int index,
        String body,
        List<String> tags,
        String notes,
        Action action,
        UUID questionId,
        UUID pendingProposalId,
        Integer duplicateOfRow,
        List<ProposalMatch> matches,
        List<ClientNameHit> clientNameHits,
        String error
) {
    public enum Action {
        /** Nothing like it: send it for review. */
        PROPOSE,
        /** A question with the same text exists: link it. */
        LINK,
        /** The question with the same text is already linked to the session. */
        ALREADY_LINKED,
        /** The same draft already waits for review in the session. */
        ALREADY_PENDING,
        /** An earlier row in the upload has the same text. */
        DUPLICATE,
        /** Names a client in {@code BLOCK} mode: move the detail into the notes. */
        BLOCKED,
        /** No question text. */
        INVALID
    }
}
