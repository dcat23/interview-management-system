'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { updateMeAction } from '../../lib/actions/me.action';
import type { UpdateMeRequest } from '../../lib/types/me';

export function useUpdateMe() {
  return useMutation({
    mutationFn: async (options: UpdateMeRequest) => {
      const response = await updateMeAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
