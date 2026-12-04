'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { bulkCreateSessionQuestionsAction } from '../../lib/actions/question.action';
import type { BulkCreateSessionQuestionsRequest } from '../../lib/types/question';

export function useBulkCreateSessionQuestions() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & BulkCreateSessionQuestionsRequest) => {
      const response = await bulkCreateSessionQuestionsAction(
        sessionId,
        options,
      );

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
