import 'server-only';

import { withApi } from '@next-feature/client/server';
import { toRecord } from '@feature/base/server';
import api from '../config/client';
import {
  createSessionSchema,
  rescheduleSessionSchema,
  transitionSessionStatusSchema,
  updateSessionSchema,
  type CreateSessionRequest,
  type CreateSessionResponse,
  type GetInterviewSessionsRequest,
  type GetInterviewSessionsResponse,
  type GetSessionByIdResponse,
  type GetSessionsByProcessResponse,
  type LookupSessionModesResponse,
  type LookupSessionRoundsResponse,
  type RescheduleSessionRequest,
  type RescheduleSessionResponse,
  type TransitionSessionStatusRequest,
  type TransitionSessionStatusResponse,
  type UpdateSessionRequest,
  type UpdateSessionResponse,
} from '../types/session';

/**
 * [get-interview-sessions]
 * next-feature@0.2.4
 */
export const getInterviewSessions = withApi(
  async (options?: GetInterviewSessionsRequest) => {
    const params = new URLSearchParams(toRecord(options));
    return api.get<GetInterviewSessionsResponse>(
      '/sessions?' + params.toString(),
    );
  },
  { fallbackData: { data: [], total: 0, page: 0, limit: 0 } },
);

/**
 * [get-sessions-by-process]
 * next-feature@0.2.4
 */
export const getSessionsByProcess = withApi(
  async (processId: string) => {
    return api.get<GetSessionsByProcessResponse>(
      `/processes/${processId}/sessions`,
    );
  },
  { fallbackData: [] },
);

/**
 * [get-session-by-id]
 * next-feature@0.2.4
 */
export const getSessionById = withApi(async (id: string) => {
  return api.get<GetSessionByIdResponse>(`/sessions/${id}`);
}, {});

/**
 * [transition-session-status]
 * next-feature@0.2.4
 */
export const transitionSessionStatus = withApi(
  async (sessionId: string, options: TransitionSessionStatusRequest) => {
    const parsed = transitionSessionStatusSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.patch<TransitionSessionStatusResponse>(
      `/sessions/${sessionId}/status`,
      parsed.data,
    );
  },
  {},
);

/**
 * [create-session]
 * next-feature@0.2.4
 */
export const createSession = withApi(
  async (processId: string, options: CreateSessionRequest) => {
    const parsed = createSessionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.post<CreateSessionResponse>(
      `/processes/${processId}/sessions`,
      parsed.data,
    );
  },
  {},
);

/**
 * [reschedule-session]
 * next-feature@0.2.4
 */
export const rescheduleSession = withApi(
  async (sessionId: string, options: RescheduleSessionRequest) => {
    const parsed = rescheduleSessionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.post<RescheduleSessionResponse>(
      `/sessions/${sessionId}/reschedule`,
      parsed.data,
    );
  },
  {},
);

/**
 * [lookup-session-modes]
 * next-feature@0.2.4
 */
export const lookupSessionModes = withApi(
  async (query?: string) => {
    const params = new URLSearchParams(toRecord({ query }));
    return api.get<LookupSessionModesResponse>(
      '/sessions/modes/lookup?' + params.toString(),
    );
  },
  { fallbackData: [] },
);

/**
 * [lookup-session-rounds]
 * next-feature@0.2.4
 */
export const lookupSessionRounds = withApi(
  async (query?: string) => {
    const params = new URLSearchParams(toRecord({ query }));
    return api.get<LookupSessionRoundsResponse>(
      '/sessions/rounds/lookup?' + params.toString(),
    );
  },
  { fallbackData: [] },
);

/**
 * [update-session]
 * next-feature@0.2.4
 */
export const updateSession = withApi(
  async (sessionId: string, options: UpdateSessionRequest) => {
    const parsed = updateSessionSchema.safeParse(options);

    if (!parsed.success) {
      throw parsed.error;
    }

    return api.patch<UpdateSessionResponse>(
      `/sessions/${sessionId}`,
      parsed.data,
    );
  },
  {},
);
