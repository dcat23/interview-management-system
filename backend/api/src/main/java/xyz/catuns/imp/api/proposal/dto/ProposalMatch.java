package xyz.catuns.imp.api.proposal.dto;

import java.util.UUID;

/**
 * An existing question close to a draft. {@code sameText} when the bodies are equal after trimming,
 * collapsing whitespace and ignoring case. {@code body} and {@code topic} are null when the
 * question is no longer available.
 */
public record ProposalMatch(UUID id, String body, String topic, boolean sameText) {
}
