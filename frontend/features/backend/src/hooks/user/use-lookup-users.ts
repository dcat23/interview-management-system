'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { lookupUsersAction } from '../../lib/actions/user.action';
import type { LookupUsersRequest } from '../../lib/types/user';

export function useLookupUsers(options: LookupUsersRequest) {
  return useQuery({
    queryKey: ['users', 'lookup', options],
    queryFn: async () => {
      const response = await lookupUsersAction(options);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
