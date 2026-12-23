package xyz.catuns.imp.api.proposal.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BulkApplyRequest(
        @NotNull UUID sessionId,
        @NotEmpty @Size(max = BulkCheckRequest.MAX_ROWS) List<Row> rows
) {
    /**
     * What the uploader chose for one row of the review list.
     *
     * @param questionId for {@code LINK}: the question to link
     */
    public record Row(Choice choice, UUID questionId, String body, List<String> tags, String notes,
                      Integer displayOrder) {
    }

    public enum Choice {
        PROPOSE, LINK, SKIP
    }
}
