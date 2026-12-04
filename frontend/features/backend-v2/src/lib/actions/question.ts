import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  bulkCreateSessionQuestionsSchema,
  linkQuestionSchema,
  unlinkQuestionSchema,
  updateQuestionSchema,
  type BulkCreateSessionQuestionsRequest,
  type BulkCreateSessionQuestionsResponse,
  type ExportQuestionsByClientResponse,
  type ExportQuestionsByTopicResponse,
  type GetQuestionByIdResponse,
  type GetQuestionsRequest,
  type GetQuestionsResponse,
  type GetSessionQuestionsResponse,
  type LinkQuestionRequest,
  type LinkQuestionResponse,
  type UnlinkQuestionRequest,
  type UnlinkQuestionResponse,
  type UpdateQuestionRequest,
  type UpdateQuestionResponse,
} from '../types/question';

/** `?clientId=...`, or nothing when it's omitted */
function clientQuery(clientId?: string) {
  return clientId ? `?${new URLSearchParams({ clientId })}` : '';
}

/**
 * [get-questions]
 * next-feature@0.2.4
 */
export const getQuestions = withApi(
  async (options?: GetQuestionsRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetQuestionsResponse>('/questions?' + params.toString());
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [export-questions-by-client]
 * next-feature@0.2.4
 */
export const exportQuestionsByClient = withApi(
  async (clientId?: string) => {
    return api.get<ExportQuestionsByClientResponse>(
      '/questions/export' + clientQuery(clientId),
    );
  },
  { fallbackData: '' },
);

/**
 * [export-questions-by-topic]
 * next-feature@0.2.4
 */
export const exportQuestionsByTopic = withApi(
  async (clientId?: string) => {
    return api.get<ExportQuestionsByTopicResponse>(
      '/questions/export/by-topic' + clientQuery(clientId),
    );
  },
  { fallbackData: '' },
);

/**
 * [update-question]
 * next-feature@0.2.4
 */
export const updateQuestion = withApi(
  async (id: string, options: UpdateQuestionRequest) => {
    const parsed = updateQuestionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.patch<UpdateQuestionResponse>(`/questions/${id}`, parsed.data);
  },
  {},
);

/**
 * [get-question-by-id]
 * next-feature@0.2.4
 */
export const getQuestionById = withApi(async (id: string) => {
  return api.get<GetQuestionByIdResponse>(`/questions/${id}`);
}, {});

/**
 * [get-session-questions]
 * next-feature@0.2.4
 */
export const getSessionQuestions = withApi(
  async (sessionId: string) => {
    return api.get<GetSessionQuestionsResponse>(
      `/sessions/${sessionId}/questions`,
    );
  },
  { fallbackData: [] },
);

/**
 * [link-question]
 * next-feature@0.2.4
 */
export const linkQuestion = withApi(
  async (sessionId: string, options: LinkQuestionRequest) => {
    const parsed = linkQuestionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.post<LinkQuestionResponse>(
      `/sessions/${sessionId}/questions`,
      parsed.data,
    );
  },
  {},
);

/**
 * [bulk-create-session-questions]
 * next-feature@0.2.4
 */
export const bulkCreateSessionQuestions = withApi(
  async (sessionId: string, options: BulkCreateSessionQuestionsRequest) => {
    const parsed = bulkCreateSessionQuestionsSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.post<BulkCreateSessionQuestionsResponse>(
      `/sessions/${sessionId}/questions/bulk`,
      parsed.data,
    );
  },
  {},
);

/**
 * [unlink-question]
 * next-feature@0.2.4
 */
export const unlinkQuestion = withApi(
  async (options: UnlinkQuestionRequest) => {
    const parsed = unlinkQuestionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    const { sessionId, questionId } = parsed.data;
    return api.delete<UnlinkQuestionResponse>(
      `/sessions/${sessionId}/questions/${questionId}`,
    );
  },
  {},
);
