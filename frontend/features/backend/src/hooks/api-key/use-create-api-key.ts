'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createApiKeyAction } from '../../lib/actions/api-key.action';
import type { CreateApiKeyRequest } from '../../lib/types/api-key';

export function useCreateApiKey() {
  return useMutation({
    mutationFn: async (options: CreateApiKeyRequest) => {
      const response = await createApiKeyAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
