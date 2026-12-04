import type {
  Page,
  Pageable,
  Question,
  SessionQuestion,
  SessionQuestionBulkSummary,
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
 * [bulk-create-session-questions]
 * next-feature@0.2.4
 *
 * Creates and links a batch of new questions to a session in one call. One
 * bad item doesn't fail the whole batch: check `results[].outcome`.
 */
export const createSessionQuestionItemSchema = z.object({
  clientId: z.string().uuid(),
  topic: z.string().min(1),
  round: z.string().min(1),
  body: z.string().min(1),
  displayOrder: z.number().int().optional(),
  notes: z.string().optional(),
});
export type CreateSessionQuestionItem = z.infer<
  typeof createSessionQuestionItemSchema
>;

export const bulkCreateSessionQuestionsSchema = z.object({
  questions: z.array(createSessionQuestionItemSchema).min(1),
});
export type BulkCreateSessionQuestionsRequest = z.infer<
  typeof bulkCreateSessionQuestionsSchema
>;
export type BulkCreateSessionQuestionsResponse = SessionQuestionBulkSummary;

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
