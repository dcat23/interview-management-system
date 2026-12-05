import type { Feedback } from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-feedback]
 * next-feature@0.2.4
 *
 * GET /sessions/:id/feedback. Any admin, marketer, or supporter may read
 * this for any session (view-all). Returns 404 when no feedback record
 * exists yet — check ApiError.of(response.error).isNotFound to distinguish
 * that from a real failure.
 */
export type GetFeedbackResponse = Feedback;

/**
 * [create-feedback]
 * next-feature@0.2.4
 *
 * POST /sessions/:id/feedback. Only the session's assigned supporter may
 * call this — supporterId is set server-side from the JWT. 409 if a
 * feedback record already exists for the session.
 */
export const createFeedbackSchema = z.object({
  body: z.string().min(1),
});
export type CreateFeedbackRequest = z.infer<typeof createFeedbackSchema>;
export type CreateFeedbackResponse = Feedback;

/**
 * [update-feedback]
 * next-feature@0.2.4
 *
 * PATCH /sessions/:id/feedback. Only the authoring supporter may call this
 * — edit-own, not view-all. Set isSubmitted: true to lock the record;
 * submittedAt is set server-side. 409 once already submitted.
 */
export const updateFeedbackSchema = z.object({
  body: z.string().optional(),
  isSubmitted: z.boolean().optional(),
});
export type UpdateFeedbackRequest = z.infer<typeof updateFeedbackSchema>;
export type UpdateFeedbackResponse = Feedback;
