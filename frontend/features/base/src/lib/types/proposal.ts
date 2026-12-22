import type { NameMatchMode } from './client';

/**
 * Question proposals: new questions wait for a reviewer before they reach the question bank.
 * Matches the backend's proposal/dto records.
 */
export type ProposalStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** A client's name found in a draft. BLOCK refuses it; WARN is kept for the reviewer. */
export interface ClientNameHit {
  clientId: string;
  clientName: string;
  mode: NameMatchMode;
  field: 'BODY' | 'TAG';
}

/** An existing question close to a draft; body and topic are null when it is no longer available. */
export interface ProposalMatch {
  id: string;
  body: string | null;
  topic: string | null;
  /** Equal to the draft after trimming, collapsing whitespace and ignoring case. */
  sameText: boolean;
}

export interface ProposalCheck {
  matches: ProposalMatch[];
  clientNameHits: ClientNameHit[];
  blocked: boolean;
}

export interface ProposalPerson {
  id: string;
  name: string | null;
}

export interface QuestionProposal {
  id: string;
  sessionId: string;
  clientId: string | null;
  clientName: string | null;
  round: string | null;
  body: string;
  tags: string[];
  notes: string | null;
  displayOrder: number;
  status: ProposalStatus;
  matches: ProposalMatch[];
  clientNameWarnings: ClientNameHit[];
  proposedBy: ProposalPerson;
  reviewedBy: ProposalPerson | null;
  reviewedAt: string | null;
  rejectionReason: string | null;
  createdQuestionId: string | null;
  createdAt: string;
}
