'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { updateSessionAction } from '../../lib/actions/session.action';
import type { UpdateSessionRequest } from '../../lib/types/session';

export function useUpdateSession() {
  return useMutation({
    mutationFn: async ({
      sessionId,
      ...options
    }: { sessionId: string } & UpdateSessionRequest) => {
      const response = await updateSessionAction(sessionId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
