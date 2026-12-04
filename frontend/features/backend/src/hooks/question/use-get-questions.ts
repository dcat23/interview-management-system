'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { getQuestionsAction } from '../../lib/actions/question.action';
import type { GetQuestionsRequest } from '../../lib/types/question';

export function useGetQuestions(options?: GetQuestionsRequest) {
  return useQuery({
    queryKey: ['questions', options],
    queryFn: async () => {
      const response = await getQuestionsAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
