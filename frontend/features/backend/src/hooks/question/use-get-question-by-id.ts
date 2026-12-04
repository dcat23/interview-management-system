'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { getQuestionByIdAction } from '../../lib/actions/question.action';

export function useGetQuestionById(id: string) {
  return useQuery({
    queryKey: ['questions', id],
    queryFn: async () => {
      const response = await getQuestionByIdAction(id);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
