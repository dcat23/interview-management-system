package xyz.catuns.imp.api.proposal.dto;

import java.util.List;

/** Optional edits made by the reviewer; each replaces the draft's when present. */
public record ApproveProposalRequest(String body, List<String> tags) {
}
