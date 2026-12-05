import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import {
  type GetMeResponse,
  updateMeSchema,
  type UpdateMeRequest,
  type UpdateMeResponse,
} from '../types/me';

/**
 * [get-me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:11 pm
 */
export const getMe = withApi(async () => {
  const response = await api.get<GetMeResponse>('/auth/me');
  return response;
}, {});

/**
 * [update-me]
 * next-feature@0.2.4
 * December 3rd 2026, 6:06:15 pm
 */
export const updateMe = withApi(async (options?: UpdateMeRequest) => {
  const parsed = updateMeSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  const response = await api.patch<UpdateMeResponse>('/auth/me', parsed.data);
  return response;
}, {});
