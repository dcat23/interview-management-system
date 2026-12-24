import type {
  Page,
  Pageable,
  Question,
  SessionQuestion,
} from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-questions]
 * next-feature@0.2.4
 *
 * `q` runs a full-text search (topic + body, ranked by relevance) on the
 * backend via plainto_tsquery. When `q` is present the backend ignores
 * `topic` — see GET /questions in the API reference.
 */
export type GetQuestionsRequest = Pageable & {
  clientId?: string;
  topic?: string;
  q?: string;
};
export type GetQuestionsResponse = Page<Question>;

/**
 * [export-questions-by-client]
 * next-feature@0.2.4
 *
 * GET /questions/export — markdown of the question bank grouped by client.
 * `clientId` scopes it to one client; omitted, the backend exports every
 * client. Returns raw markdown text (not JSON).
 */
export type ExportQuestionsByClientResponse = string;

/**
 * [export-questions-by-topic]
 * next-feature@0.2.4
 *
 * GET /questions/export/by-topic — markdown of the question bank grouped by
 * topic, optionally scoped to `clientId`.
 */
export type ExportQuestionsByTopicResponse = string;

/**
 * [update-question]
 * next-feature@0.2.4
 *
 * PATCH /questions/:id — partial update of topic/round/body. Admin only.
 * The backend snapshots the prior version and bumps `version`. Edits the
 * shared question-bank entry, so every session linking it sees the change.
 */
export const updateQuestionSchema = z.object({
  topic: z.string().min(1).optional(),
  round: z.string().min(1).optional(),
  body: z.string().min(1).optional(),
});
export type UpdateQuestionRequest = z.infer<typeof updateQuestionSchema>;
export type UpdateQuestionResponse = Question;

/**
 * [get-question-by-id]
 * next-feature@0.2.4
 */
export type GetQuestionByIdResponse = Question;

/**
 * [get-session-questions]
 * next-feature@0.2.4
 */
export type GetSessionQuestionsResponse = SessionQuestion[];

/**
 * [link-question]
 * next-feature@0.2.4
 */
export const linkQuestionSchema = z.object({
  questionId: z.string().uuid(),
  displayOrder: z.number().int().optional(),
  notes: z.string().optional(),
});
export type LinkQuestionRequest = z.infer<typeof linkQuestionSchema>;
export type LinkQuestionResponse = SessionQuestion;

/**
 * [unlink-question]
 * next-feature@0.2.4
 */
export const unlinkQuestionSchema = z.object({
  sessionId: z.string().uuid(),
  questionId: z.string().uuid(),
});
export type UnlinkQuestionRequest = z.infer<typeof unlinkQuestionSchema>;
export type UnlinkQuestionResponse = void;

/**
 * [reorder-session-questions]
 * next-feature@0.2.4
 *
 * PUT /sessions/:id/questions/order. Admin, or the session's assigned
 * supporter. Linked questions left out of the list follow in their current
 * order. 404 if one isn't linked to the session.
 */
export const reorderSessionQuestionsSchema = z.object({
  questionIds: z.array(z.string().uuid()).min(1),
});
export type ReorderSessionQuestionsRequest = z.infer<
  typeof reorderSessionQuestionsSchema
>;
export type ReorderSessionQuestionsResponse = void;
