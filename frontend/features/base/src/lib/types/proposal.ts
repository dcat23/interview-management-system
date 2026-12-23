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

/**
 * Bulk upload. The review list proposes an action per row and saves nothing; the uploader's
 * choices are then applied row by row. Matches proposal/dto/BulkCheckRow and BulkApplyResponse.
 */
export type BulkCheckAction =
  | 'PROPOSE'
  | 'LINK'
  | 'ALREADY_LINKED'
  | 'ALREADY_PENDING'
  | 'DUPLICATE'
  | 'BLOCKED'
  | 'INVALID';

export interface BulkProposalRow {
  body: string;
  tags?: string[];
  notes?: string;
}

export interface BulkCheckRow {
  index: number;
  body: string | null;
  /** The tags a proposal would carry: the session's technology when none were given. */
  tags: string[];
  notes: string | null;
  action: BulkCheckAction;
  /** LINK and ALREADY_LINKED: the question with the same text. */
  questionId: string | null;
  /** ALREADY_PENDING: the proposal already waiting. */
  pendingProposalId: string | null;
  /** DUPLICATE: the earlier row with the same text. */
  duplicateOfRow: number | null;
  matches: ProposalMatch[];
  clientNameHits: ClientNameHit[];
  /** INVALID: why. */
  error: string | null;
}

export interface BulkCheck {
  rows: BulkCheckRow[];
  counts: Record<BulkCheckAction, number>;
}

export type BulkApplyChoice = 'PROPOSE' | 'LINK' | 'SKIP';

export type BulkApplyOutcome = 'PROPOSED' | 'ALREADY_PENDING' | 'LINKED' | 'SKIPPED' | 'FAILED';

export interface BulkApplyResult {
  index: number;
  outcome: BulkApplyOutcome;
  proposalId: string | null;
  questionId: string | null;
  error: string | null;
  /** CLIENT_NAME_IN_QUESTION when a client name blocked the row. */
  code: string | null;
}

export interface BulkApplySummary {
  total: number;
  proposed: number;
  linked: number;
  skipped: number;
  failed: number;
  results: BulkApplyResult[];
}
