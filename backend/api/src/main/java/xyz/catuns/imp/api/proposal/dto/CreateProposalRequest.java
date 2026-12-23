package xyz.catuns.imp.api.proposal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.List;
import java.util.UUID;

/**
 * @param tags  the bank tags; the session's technology when empty
 * @param notes for the session's link, where client details belong; not checked for client names
 */
public record CreateProposalRequest(
        @NotNull UUID sessionId,
        @NotBlank String body,
        List<String> tags,
        String notes,
        Integer displayOrder
) {
}
