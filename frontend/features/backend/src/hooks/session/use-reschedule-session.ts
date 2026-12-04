'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { rescheduleSessionAction } from '../../lib/actions/session.action';
import type { RescheduleSessionRequest } from '../../lib/types/session';

export function useRescheduleSession() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & RescheduleSessionRequest) => {
      const response = await rescheduleSessionAction(sessionId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
