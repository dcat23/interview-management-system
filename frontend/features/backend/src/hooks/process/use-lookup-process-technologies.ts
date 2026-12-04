'use client';

import { useQuery } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { lookupProcessTechnologiesAction } from '../../lib/actions/process.action';

export function useLookupProcessTechnologies(query?: string) {
  return useQuery({
    queryKey: ['processes', 'technologies', query],
    queryFn: async () => {
      const response = await lookupProcessTechnologiesAction(query);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
