'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { updateFeedbackAction } from '../../lib/actions/feedback.action';
import type { UpdateFeedbackRequest } from '../../lib/types/feedback';

export function useUpdateFeedback() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & UpdateFeedbackRequest) => {
      const response = await updateFeedbackAction(sessionId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
