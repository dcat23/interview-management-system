'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createProcessAction } from '../../lib/actions/process.action';
import type { CreateProcessRequest } from '../../lib/types/process';

export function useCreateProcess() {
  return useMutation({
    mutationFn: async (options: CreateProcessRequest) => {
      const response = await createProcessAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
