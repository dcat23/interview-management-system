'use client';

import { useQuery } from '@tanstack/react-query';
import { getClientsAction } from '../../lib/actions/client.action';

export function useClients() {
  return useQuery({
    queryKey: ['clients', 'filter-options'],
    queryFn: async () => {
      const { data } = await getClientsAction({
        page: 0,
        limit: 100,
        isActive: true,
        sort: 'name,asc',
      });
      return data;
    },
    staleTime: 5 * 60 * 1000,
  });
}
