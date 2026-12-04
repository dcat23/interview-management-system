'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { getUsersAction } from '../../lib/actions/user.action';
import type { GetUsersRequest } from '../../lib/types/user';

export function useGetUsers(options?: GetUsersRequest) {
  return useQuery({
    queryKey: ['users', options],
    queryFn: async () => {
      const response = await getUsersAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
