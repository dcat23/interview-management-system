'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { getFeedbackAction } from '../../lib/actions/feedback.action';

export function useGetFeedback(sessionId: string) {
  return useQuery({
    queryKey: ['feedback', sessionId],
    queryFn: async () => {
      const response = await getFeedbackAction(sessionId);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
