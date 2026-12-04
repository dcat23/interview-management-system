import type {
  InterviewSession,
  Page,
  Pageable,
  SessionStatus,
} from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-interview-sessions]
 * next-feature@0.2.4
 */
export type GetInterviewSessionsRequest = Pageable & {
  status?: SessionStatus;
  processId?: string;
  supporterId?: string;
  /** Matches sessions whose process belongs to this client. */
  clientId?: string;
  /** Case-insensitive contains match. */
  round?: string;
  search?: string;
  /** yyyy-MM-dd, inclusive - filters on scheduledAt. */
  scheduledFrom?: string;
  /** yyyy-MM-dd, inclusive - filters on scheduledAt. */
  scheduledTo?: string;
  /** e.g. "scheduledAt,asc" - see GET /sessions in the API reference for sortable fields. */
  sort?: string;
};
export type GetInterviewSessionsResponse = Page<InterviewSession>;

/**
 * [get-sessions-by-process]
 * next-feature@0.2.4
 *
 * GET /processes/:id/sessions returns a plain array, not a paginated envelope.
 */
export type GetSessionsByProcessResponse = InterviewSession[];

/**
 * [get-session-by-id]
 * next-feature@0.2.4
 */
export type GetSessionByIdResponse = InterviewSession;

/**
 * [transition-session-status]
 * next-feature@0.2.4
 *
 * PATCH /sessions/:id/status. Applies a status transition through the
 * session's state machine. 403 if the caller's role isn't permitted for the
 * from/to pair, 409 if the transition is invalid for the current status.
 */
export const transitionSessionStatusSchema = z.object({
  targetStatus: z.enum([
    'SCHEDULED',
    'IN_REVIEW',
    'PASSED',
    'REJECTED',
    'NO_SHOW',
    'CANCELLED',
    'RESCHEDULED',
  ]),
});
export type TransitionSessionStatusRequest = z.infer<
  typeof transitionSessionStatusSchema
>;
export type TransitionSessionStatusResponse = InterviewSession;

/**
 * [create-session]
 * next-feature@0.2.4
 *
 * POST /processes/:id/sessions. Admin and marketer roles only. `mode` is
 * free text on the backend (varchar), not an enum.
 */
const sessionFields = {
  supporterId: z.string().uuid(),
  round: z.string().trim().min(1),
  mode: z.string().trim().min(1),
  durationMinutes: z.number().int().positive(),
  description: z.string().trim().optional(),
  /** ISO-8601 instant. */
  scheduledAt: z.string().datetime(),
};

export const createSessionSchema = z.object(sessionFields);
export type CreateSessionRequest = z.infer<typeof createSessionSchema>;
export type CreateSessionResponse = InterviewSession;

/**
 * [reschedule-session]
 * next-feature@0.2.4
 *
 * POST /sessions/:id/reschedule. Admin and marketer roles only. Marks the
 * session RESCHEDULED and creates its replacement under the same process in
 * one transaction; returns the new session. 409 if the session's current
 * status can't be rescheduled.
 */
export const rescheduleSessionSchema = createSessionSchema;
export type RescheduleSessionRequest = z.infer<typeof rescheduleSessionSchema>;
export type RescheduleSessionResponse = InterviewSession;

/**
 * [lookup-session-modes]
 * next-feature@0.2.4
 *
 * GET /sessions/modes/lookup. Autocomplete over modes already in use (free
 * text on the backend). Blank query returns the most-used. Capped at 20.
 */
export type LookupSessionModesResponse = string[];

/**
 * [lookup-session-rounds]
 * next-feature@0.2.4
 *
 * GET /sessions/rounds/lookup. Autocomplete over rounds already in use (free
 * text on the backend). Blank query returns the most-used. Capped at 20.
 */
export type LookupSessionRoundsResponse = string[];

/**
 * [update-session]
 * next-feature@0.2.4
 *
 * PATCH /sessions/:id. Admin and marketer roles only. Partial — omitted
 * fields are left unchanged. 404 if the supporterId doesn't exist.
 */
export const updateSessionSchema = z.object({
  supporterId: z.string().uuid().optional(),
  round: z.string().trim().min(1).optional(),
  mode: z.string().trim().min(1).optional(),
  durationMinutes: z.number().int().positive().optional(),
  description: z.string().trim().optional(),
  /** ISO-8601 instant. */
  scheduledAt: z.string().datetime().optional(),
});
export type UpdateSessionRequest = z.infer<typeof updateSessionSchema>;
export type UpdateSessionResponse = InterviewSession;
