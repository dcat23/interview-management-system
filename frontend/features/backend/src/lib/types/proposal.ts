import type {
  BulkApplySummary,
  BulkCheck,
  Page,
  Pageable,
  ProposalCheck,
  ProposalStatus,
  QuestionProposal,
} from '@feature/base/server';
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

/** Most rows in one bulk upload; the backend refuses more. */
export const BULK_MAX_ROWS = 100;

const bulkRowSchema = z.object({
  body: z.string(),
  tags: z.array(z.string()).optional(),
  notes: z.string().optional(),
});

/**
 * [check-bulk-question-proposals]
 *
 * POST /question-proposals/bulk/check. The review list: per row, close questions, client-name
 * hits and the proposed action. Saves nothing.
 */
export const checkBulkProposalsSchema = z.object({
  sessionId: z.string().uuid(),
  rows: z.array(bulkRowSchema).min(1).max(BULK_MAX_ROWS),
});
export type CheckBulkProposalsRequest = z.infer<typeof checkBulkProposalsSchema>;
export type CheckBulkProposalsResponse = BulkCheck;

/**
 * [apply-bulk-question-proposals]
 *
 * POST /question-proposals/bulk. Each row is sent for review, linked or skipped on its own.
 */
export const applyBulkProposalsSchema = z.object({
  sessionId: z.string().uuid(),
  rows: z
    .array(
      z.object({
        choice: z.enum(['PROPOSE', 'LINK', 'SKIP']),
        questionId: z.string().uuid().optional(),
        body: z.string().optional(),
        tags: z.array(z.string()).optional(),
        notes: z.string().optional(),
        displayOrder: z.number().int().optional(),
      }),
    )
    .min(1)
    .max(BULK_MAX_ROWS),
});
export type ApplyBulkProposalsRequest = z.infer<typeof applyBulkProposalsSchema>;
export type ApplyBulkProposalsResponse = BulkApplySummary;
