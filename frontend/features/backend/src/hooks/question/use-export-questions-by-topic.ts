'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { exportQuestionsByTopicAction } from '../../lib/actions/question.action';

export function useExportQuestionsByTopic(clientId?: string) {
  return useQuery({
    queryKey: ['questions', 'export', 'topic', clientId],
    queryFn: async () => {
      const response = await exportQuestionsByTopicAction(clientId);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
