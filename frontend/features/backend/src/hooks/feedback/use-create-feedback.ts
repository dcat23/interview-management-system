'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createFeedbackAction } from '../../lib/actions/feedback.action';
import type { CreateFeedbackRequest } from '../../lib/types/feedback';

export function useCreateFeedback() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & CreateFeedbackRequest) => {
      const response = await createFeedbackAction(sessionId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
