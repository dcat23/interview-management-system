'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { lookupSessionRoundsAction } from '../../lib/actions/session.action';

export function useLookupSessionRounds(query?: string) {
  return useQuery({
    queryKey: ['sessions', 'rounds', query],
    queryFn: async () => {
      const response = await lookupSessionRoundsAction(query);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
