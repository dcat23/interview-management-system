import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import {
  createApiKeySchema,
  revokeApiKeySchema,
  type CreateApiKeyRequest,
  type CreateApiKeyResponse,
  type GetApiKeysResponse,
  type RevokeApiKeyRequest,
  type RevokeApiKeyResponse,
} from '../types/api-key';

/**
 * [get-api-keys]
 * next-feature@0.2.4
 */
export const getApiKeys = withApi(
  async () => {
    return api.get<GetApiKeysResponse>('/api-keys');
  },
  { fallbackData: [] },
);

/**
 * [create-api-key]
 * next-feature@0.2.4
 */
export const createApiKey = withApi(async (options: CreateApiKeyRequest) => {
  const parsed = createApiKeySchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  return api.post<CreateApiKeyResponse>('/api-keys', parsed.data);
}, {});

/**
 * [revoke-api-key]
 * next-feature@0.2.4
 */
export const revokeApiKey = withApi(async (options: RevokeApiKeyRequest) => {
  const parsed = revokeApiKeySchema.safeParse(options);

  if (!parsed.success) {
    throw parsed.error;
  }

  const { id } = parsed.data;
  return api.delete<RevokeApiKeyResponse>(`/api-keys/${id}`);
}, {});
