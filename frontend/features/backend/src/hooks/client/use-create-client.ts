'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createClientAction } from '../../lib/actions/client.action';
import type { CreateClientRequest } from '../../lib/types/client';

export function useCreateClient() {
  return useMutation({
    mutationFn: async (options: CreateClientRequest) => {
      const response = await createClientAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
