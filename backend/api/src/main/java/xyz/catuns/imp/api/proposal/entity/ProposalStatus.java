package xyz.catuns.imp.api.proposal.entity;

public enum ProposalStatus {
    PENDING,
    /** Posted to the question bank and linked to the proposal's session. */
    APPROVED,
    /** Nothing created; the reason is kept. */
    REJECTED
}
