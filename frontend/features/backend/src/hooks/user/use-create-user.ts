'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { createUserAction } from '../../lib/actions/user.action';
import type { CreateUserRequest } from '../../lib/types/user';

export function useCreateUser() {
  return useMutation({
    mutationFn: async (options: CreateUserRequest) => {
      const response = await createUserAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
