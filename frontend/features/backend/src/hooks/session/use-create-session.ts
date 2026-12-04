'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createSessionAction } from '../../lib/actions/session.action';
import type { CreateSessionRequest } from '../../lib/types/session';

export function useCreateSession() {
  return useMutation({
    mutationFn: async ({
      processId,
      ...options
    }: { processId: string } & CreateSessionRequest) => {
      const response = await createSessionAction(processId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
