package xyz.catuns.imp.api.proposal.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BulkCheckRequest(
        @NotNull UUID sessionId,
        @NotEmpty @Size(max = BulkCheckRequest.MAX_ROWS) List<BulkProposalRow> rows
) {
    public static final int MAX_ROWS = 100;
}
