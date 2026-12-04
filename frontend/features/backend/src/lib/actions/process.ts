import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  createProcessSchema,
  updateProcessSchema,
  type CreateProcessRequest,
  type CreateProcessResponse,
  type GetInterviewProcessesRequest,
  type GetInterviewProcessesResponse,
  type GetProcessByIdResponse,
  type LookupProcessTechnologiesResponse,
  type UpdateProcessRequest,
  type UpdateProcessResponse,
} from '../types/process';

/**
 * [get-interview-processes]
 * next-feature@0.2.4
 */
export const getInterviewProcesses = withApi(
  async (options?: GetInterviewProcessesRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetInterviewProcessesResponse>(
      '/processes?' + params.toString(),
    );
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [get-process-by-id]
 * next-feature@0.2.4
 */
export const getProcessById = withApi(async (id: string) => {
  return api.get<GetProcessByIdResponse>(`/processes/${id}`);
}, {});

/**
 * [create-process]
 * next-feature@0.2.4
 */
export const createProcess = withApi(async (options: CreateProcessRequest) => {
  const parsed = createProcessSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateProcessResponse>('/processes', parsed.data);
}, {});

/**
 * [lookup-process-technologies]
 * next-feature@0.2.4
 */
export const lookupProcessTechnologies = withApi(
  async (query?: string) => {
    const params = new URLSearchParams(toRecord({ query }));
    return api.get<LookupProcessTechnologiesResponse>(
      '/processes/technologies/lookup?' + params.toString(),
    );
  },
  { fallbackData: [] },
);

/**
 * [update-process]
 * next-feature@0.2.4
 */
export const updateProcess = withApi(
  async (processId: string, options: UpdateProcessRequest) => {
    const parsed = updateProcessSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.patch<UpdateProcessResponse>(
      `/processes/${processId}`,
      parsed.data,
    );
  },
  {},
);
