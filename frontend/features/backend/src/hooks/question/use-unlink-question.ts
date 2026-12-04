'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { unlinkQuestionAction } from '../../lib/actions/question.action';
import type { UnlinkQuestionRequest } from '../../lib/types/question';

export function useUnlinkQuestion() {
  return useMutation({
    mutationFn: async (options: UnlinkQuestionRequest) => {
      const response = await unlinkQuestionAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
