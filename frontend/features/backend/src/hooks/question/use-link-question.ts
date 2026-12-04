'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { linkQuestionAction } from '../../lib/actions/question.action';
import type { LinkQuestionRequest } from '../../lib/types/question';

export function useLinkQuestion() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & LinkQuestionRequest) => {
      const response = await linkQuestionAction(sessionId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
