'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { revokeApiKeyAction } from '../../lib/actions/api-key.action';
import type { RevokeApiKeyRequest } from '../../lib/types/api-key';

export function useRevokeApiKey() {
  return useMutation({
    mutationFn: async (options: RevokeApiKeyRequest) => {
      const response = await revokeApiKeyAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
