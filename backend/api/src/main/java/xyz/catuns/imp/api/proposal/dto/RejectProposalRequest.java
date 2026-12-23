package xyz.catuns.imp.api.proposal.dto;

import jakarta.validation.constraints.NotBlank;

public record RejectProposalRequest(@NotBlank String reason) {
}
