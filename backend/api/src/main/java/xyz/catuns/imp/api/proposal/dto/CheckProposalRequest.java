package xyz.catuns.imp.api.proposal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

public record CheckProposalRequest(
        @NotNull UUID sessionId,
        @NotBlank String body,
        List<String> tags
) {
}
