'use client';

import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { getInterviewProcessesAction } from '../../lib/actions/process.action';
import type { ProcessStatus } from '@feature/base/server';

interface UseProcessesParams {
  page: number;
  limit: number;
  search?: string;
  status?: ProcessStatus;
  clientId?: string;
  /** yyyy-MM-dd, inclusive - filters on startedAt. */
  startedFrom?: string;
  /** yyyy-MM-dd, inclusive - filters on startedAt. */
  startedTo?: string;
  /** Any SCHEDULED/IN_REVIEW/RESCHEDULED session. false + status ACTIVE = stalled. */
  hasPendingSession?: boolean;
  sort?: string;
}

export function useProcesses({
  page,
  limit,
  search,
  status,
  clientId,
  startedFrom,
  startedTo,
  hasPendingSession,
  sort,
}: UseProcessesParams) {
  return useQuery({
    queryKey: [
      'processes',
      {
        page,
        limit,
        search,
        status,
        clientId,
        startedFrom,
        startedTo,
        hasPendingSession,
        sort,
      },
    ],
    queryFn: async () => {
      const { data } = await getInterviewProcessesAction({
        page,
        limit,
        search,
        status,
        clientId,
        startedFrom,
        startedTo,
        hasPendingSession,
        sort,
      });
      return data;
    },
    placeholderData: keepPreviousData,
  });
}
