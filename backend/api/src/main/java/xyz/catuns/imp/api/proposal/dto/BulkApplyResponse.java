package xyz.catuns.imp.api.proposal.dto;

import java.util.List;
import java.util.UUID;

/** Each row is applied on its own: one failure does not undo the others. */
public record BulkApplyResponse(int total, int proposed, int linked, int skipped, int failed, List<Result> results) {

    /**
     * @param proposalId for {@code PROPOSED} and {@code ALREADY_PENDING}
     * @param questionId for {@code LINKED}
     * @param code       for {@code FAILED}, when the cause has one ({@code CLIENT_NAME_IN_QUESTION})
     */
    public record Result(int index, Outcome outcome, UUID proposalId, UUID questionId, String error, String code) {
    }

    public enum Outcome {
        PROPOSED, ALREADY_PENDING, LINKED, SKIPPED, FAILED
    }

    public static BulkApplyResponse from(List<Result> results) {
        int proposed = 0, linked = 0, skipped = 0, failed = 0;
        for (Result r : results) {
            switch (r.outcome()) {
                case PROPOSED, ALREADY_PENDING -> proposed++;
                case LINKED -> linked++;
                case SKIPPED -> skipped++;
                case FAILED -> failed++;
            }
        }
        return new BulkApplyResponse(results.size(), proposed, linked, skipped, failed, results);
    }
}
