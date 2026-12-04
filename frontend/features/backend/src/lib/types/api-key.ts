import type { ApiKey, ApiKeyCreated } from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-api-keys]
 * next-feature@0.2.4
 *
 * GET /api-keys. Returns the caller's own keys only — admin and supporter
 * roles. Not paginated.
 */
export type GetApiKeysResponse = ApiKey[];

/**
 * [create-api-key]
 * next-feature@0.2.4
 *
 * POST /api-keys. Issues an AI_AGENT-scoped key owned by the caller. The
 * raw key and bearer token are in this response only — surface them
 * immediately, they can't be fetched again.
 */
export const createApiKeySchema = z.object({
  name: z.string().trim().min(1),
  expiresInDays: z.number().int().min(1).max(180).optional(),
});
export type CreateApiKeyRequest = z.infer<typeof createApiKeySchema>;
export type CreateApiKeyResponse = ApiKeyCreated;

/**
 * [revoke-api-key]
 * next-feature@0.2.4
 *
 * DELETE /api-keys/:id. Soft-revokes — the key stays in the list with
 * revoked: true. Owner or admin.
 */
export const revokeApiKeySchema = z.object({
  id: z.string().uuid(),
});
export type RevokeApiKeyRequest = z.infer<typeof revokeApiKeySchema>;
export type RevokeApiKeyResponse = void;
