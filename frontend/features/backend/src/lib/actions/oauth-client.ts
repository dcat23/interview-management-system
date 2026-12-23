import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import {
  createOAuthClientSchema,
  deleteOAuthClientSchema,
  type CreateOAuthClientRequest,
  type CreateOAuthClientResponse,
  type DeleteOAuthClientRequest,
  type DeleteOAuthClientResponse,
  type GetOAuthClientsResponse,
} from '../types/oauth-client';

/**
 * [get-oauth-clients]
 */
export const getOAuthClients = withApi(
  async () => {
    return api.get<GetOAuthClientsResponse>('/oauth-clients');
  },
  { fallbackData: [] },
);

/**
 * [create-oauth-client]
 */
export const createOAuthClient = withApi(async (options: CreateOAuthClientRequest) => {
  const parsed = createOAuthClientSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateOAuthClientResponse>('/oauth-clients', parsed.data);
}, {});

/**
 * [delete-oauth-client]
 */
export const deleteOAuthClient = withApi(async (options: DeleteOAuthClientRequest) => {
  const parsed = deleteOAuthClientSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.delete<DeleteOAuthClientResponse>(`/oauth-clients/${parsed.data.id}`);
}, {});
