import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import {
  createFeedbackSchema,
  updateFeedbackSchema,
  type CreateFeedbackRequest,
  type CreateFeedbackResponse,
  type GetFeedbackResponse,
  type UpdateFeedbackRequest,
  type UpdateFeedbackResponse,
} from '../types/feedback';

/**
 * [get-feedback]
 * next-feature@0.2.4
 */
export const getFeedback = withApi(async (sessionId: string) => {
  return api.get<GetFeedbackResponse>(`/sessions/${sessionId}/feedback`);
}, {});

/**
 * [create-feedback]
 * next-feature@0.2.4
 */
export const createFeedback = withApi(
  async (sessionId: string, options: CreateFeedbackRequest) => {
    const parsed = createFeedbackSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.post<CreateFeedbackResponse>(
      `/sessions/${sessionId}/feedback`,
      parsed.data,
    );
  },
  {},
);

/**
 * [update-feedback]
 * next-feature@0.2.4
 */
export const updateFeedback = withApi(
  async (sessionId: string, options: UpdateFeedbackRequest) => {
    const parsed = updateFeedbackSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.patch<UpdateFeedbackResponse>(
      `/sessions/${sessionId}/feedback`,
      parsed.data,
    );
  },
  {},
);
