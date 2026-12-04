import type {
  InterviewProcess,
  Page,
  Pageable,
  ProcessStatus,
} from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-interview-processes]
 * next-feature@0.2.4
 */
export type GetInterviewProcessesRequest = Pageable & {
  search?: string;
  status?: ProcessStatus;
  clientId?: string;
  /** yyyy-MM-dd, inclusive - filters on startedAt. */
  startedFrom?: string;
  /** yyyy-MM-dd, inclusive - filters on startedAt. */
  startedTo?: string;
  /** Any SCHEDULED/IN_REVIEW/RESCHEDULED session. false + status ACTIVE = stalled. */
  hasPendingSession?: boolean;
  /** e.g. "candidateName,asc" - see GET /processes in the API reference for sortable fields. */
  sort?: string;
};
export type GetInterviewProcessesResponse = Page<InterviewProcess>;

/**
 * [get-process-by-id]
 * next-feature@0.2.4
 */
export type GetProcessByIdResponse = InterviewProcess;

/**
 * [create-process]
 * next-feature@0.2.4
 *
 * POST /processes. Admin and marketer roles only.
 */
export const createProcessSchema = z.object({
  candidateId: z.string().uuid(),
  clientId: z.string().uuid(),
  marketerId: z.string().uuid(),
  technology: z.string().trim().min(1),
  jobId: z.string().trim().optional(),
  description: z.string().trim().optional(),
});
export type CreateProcessRequest = z.infer<typeof createProcessSchema>;
export type CreateProcessResponse = InterviewProcess;

/**
 * [lookup-process-technologies]
 * next-feature@0.2.4
 *
 * GET /processes/technologies/lookup. Autocomplete over technologies already
 * in use (free text on the backend). Blank query returns the most-used.
 * Capped at 20.
 */
export type LookupProcessTechnologiesResponse = string[];

/**
 * [update-process]
 * next-feature@0.2.4
 *
 * PATCH /processes/:id. Admin and marketer roles only. Partial — omitted
 * fields are left unchanged.
 */
export const updateProcessSchema = z.object({
  technology: z.string().trim().min(1).optional(),
  jobId: z.string().trim().optional(),
  description: z.string().trim().optional(),
  status: z.enum(['ACTIVE', 'COMPLETED', 'WITHDRAWN', 'CANCELLED']).optional(),
  /** ISO-8601 instant. */
  closedAt: z.string().datetime().optional(),
});
export type UpdateProcessRequest = z.infer<typeof updateProcessSchema>;
export type UpdateProcessResponse = InterviewProcess;
