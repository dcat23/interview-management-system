import type { Page, Pageable, ProposalCheck, ProposalStatus, QuestionProposal } from '@feature/base/server';
import { z } from 'zod';

/**
 * [check-question-proposal]
 *
 * POST /question-proposals/check. Close questions and client-name hits for a draft; saves nothing.
 */
export const checkProposalSchema = z.object({
  sessionId: z.string().uuid(),
  body: z.string().trim().min(1),
  tags: z.array(z.string()).optional(),
});
export type CheckProposalRequest = z.infer<typeof checkProposalSchema>;
export type CheckProposalResponse = ProposalCheck;

/**
 * [create-question-proposal]
 *
 * POST /question-proposals. 201 for a new proposal, 200 with the pending one when the same
 * draft already waits; 422 CLIENT_NAME_IN_QUESTION when it names a BLOCK client.
 */
export const createProposalSchema = z.object({
  sessionId: z.string().uuid(),
  body: z.string().trim().min(1),
  tags: z.array(z.string()).optional(),
  notes: z.string().optional(),
  displayOrder: z.number().int().optional(),
});
export type CreateProposalRequest = z.infer<typeof createProposalSchema>;
export type CreateProposalResponse = QuestionProposal;

/**
 * [get-question-proposals]
 *
 * GET /question-proposals. Admin and reviewer.
 */
export type GetProposalsRequest = Pageable & {
  status?: ProposalStatus;
  /** e.g. "createdAt,asc" (the default) or "reviewedAt,desc". */
  sort?: string;
};
export type GetProposalsResponse = Page<QuestionProposal>;

/** [get-session-question-proposals] GET /sessions/:id/question-proposals, newest first. */
export type GetSessionProposalsResponse = QuestionProposal[];

/**
 * [approve-question-proposal]
 *
 * POST /question-proposals/:id/approve. Optional edits replace the draft's and are checked again.
 */
export const approveProposalSchema = z.object({
  id: z.string().uuid(),
  body: z.string().trim().min(1).optional(),
  tags: z.array(z.string()).optional(),
});
export type ApproveProposalRequest = z.infer<typeof approveProposalSchema>;
export type ApproveProposalResponse = QuestionProposal;

/** [reject-question-proposal] POST /question-proposals/:id/reject. */
export const rejectProposalSchema = z.object({
  id: z.string().uuid(),
  reason: z.string().trim().min(1),
});
export type RejectProposalRequest = z.infer<typeof rejectProposalSchema>;
export type RejectProposalResponse = QuestionProposal;
