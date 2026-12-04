'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { updateProcessAction } from '../../lib/actions/process.action';
import type { UpdateProcessRequest } from '../../lib/types/process';

export function useUpdateProcess() {
  return useMutation({
    mutationFn: async ({
      processId,
      ...options
    }: { processId: string } & UpdateProcessRequest) => {
      const response = await updateProcessAction(processId, options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
