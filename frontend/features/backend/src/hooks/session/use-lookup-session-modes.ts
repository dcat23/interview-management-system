'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { lookupSessionModesAction } from '../../lib/actions/session.action';

export function useLookupSessionModes(query?: string) {
  return useQuery({
    queryKey: ['sessions', 'modes', query],
    queryFn: async () => {
      const response = await lookupSessionModesAction(query);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
