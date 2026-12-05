'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { getSessionQuestionsAction } from '../../lib/actions/question.action';

export function useGetSessionQuestions(sessionId: string) {
  return useQuery({
    queryKey: ['session-questions', sessionId],
    queryFn: async () => {
      const response = await getSessionQuestionsAction(sessionId);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
