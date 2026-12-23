package xyz.catuns.imp.api.proposal.dto;

import java.util.List;

/** What submitting the draft would find; nothing is saved. {@code blocked} when any hit is {@code BLOCK}. */
public record ProposalCheckResponse(List<ProposalMatch> matches, List<ClientNameHit> clientNameHits, boolean blocked) {
}
