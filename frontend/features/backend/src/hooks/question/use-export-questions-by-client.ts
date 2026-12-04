'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { exportQuestionsByClientAction } from '../../lib/actions/question.action';

export function useExportQuestionsByClient(clientId?: string) {
  return useQuery({
    queryKey: ['questions', 'export', 'client', clientId],
    queryFn: async () => {
      const response = await exportQuestionsByClientAction(clientId);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
