import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  type GetCandidateByIdResponse,
  type GetCandidatesRequest,
  type GetCandidatesResponse,
} from '../types/candidate';

/**
 * [get-candidates]
 * next-feature@0.2.4
 */
export const getCandidates = withApi(
  async (options?: GetCandidatesRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetCandidatesResponse>('/candidates?' + params.toString());
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [get-candidate-by-id]
 * next-feature@0.2.4
 */
export const getCandidateById = withApi(async (id: string) => {
  return api.get<GetCandidateByIdResponse>(`/candidates/${id}`);
}, {});
