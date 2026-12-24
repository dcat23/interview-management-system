import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import {
  createOAuthHandoffSchema,
  disconnectOAuthConnectionSchema,
  getOAuthAppSchema,
  type CreateOAuthHandoffRequest,
  type CreateOAuthHandoffResponse,
  type DisconnectOAuthConnectionRequest,
  type DisconnectOAuthConnectionResponse,
  type GetOAuthAppRequest,
  type GetOAuthAppResponse,
  type GetOAuthConnectionsResponse,
} from '../types/oauth-connection';

/**
 * [get-oauth-connections]
 */
export const getOAuthConnections = withApi(
  async () => {
    return api.get<GetOAuthConnectionsResponse>('/oauth-connections');
  },
  { fallbackData: [] },
);

/**
 * [disconnect-oauth-connection]
 */
export const disconnectOAuthConnection = withApi(async (options: DisconnectOAuthConnectionRequest) => {
  const parsed = disconnectOAuthConnectionSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.delete<DisconnectOAuthConnectionResponse>(
    `/oauth-connections/${encodeURIComponent(parsed.data.clientId)}`,
  );
}, {});

/**
 * [get-oauth-app]
 */
export const getOAuthApp = withApi(async (options: GetOAuthAppRequest) => {
  const parsed = getOAuthAppSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.get<GetOAuthAppResponse>(`/oauth-apps/${encodeURIComponent(parsed.data.clientId)}`);
}, {});

/**
 * [create-oauth-handoff]
 */
export const createOAuthHandoff = withApi(async (options: CreateOAuthHandoffRequest) => {
  const parsed = createOAuthHandoffSchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateOAuthHandoffResponse>('/oauth-handoffs', parsed.data);
}, {});
