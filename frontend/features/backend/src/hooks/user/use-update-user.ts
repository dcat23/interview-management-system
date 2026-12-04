'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { updateUserAction } from '../../lib/actions/user.action';
import type { UpdateUserRequest } from '../../lib/types/user';

export function useUpdateUser() {
  return useMutation({
    mutationFn: async (options: UpdateUserRequest) => {
      const response = await updateUserAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
