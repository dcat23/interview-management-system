package xyz.catuns.imp.api.proposal.dto;

import xyz.catuns.imp.api.proposal.entity.ProposalStatus;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ProposalResponse(
        UUID id,
        UUID sessionId,
        UUID clientId,
        String clientName,
        String round,
        String body,
        List<String> tags,
        String notes,
        int displayOrder,
        ProposalStatus status,
        List<ProposalMatch> matches,
        List<ClientNameHit> clientNameWarnings,
        Person proposedBy,
        Person reviewedBy,
        Instant reviewedAt,
        String rejectionReason,
        UUID createdQuestionId,
        Instant createdAt
) {

    public record Person(UUID id, String name) {
    }
}
