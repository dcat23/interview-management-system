import type { OAuthClient, OAuthClientCreated } from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-oauth-clients]
 *
 * GET /oauth-clients. The caller's own pre-registered clients, admin and
 * supporter roles. Not paginated.
 */
export type GetOAuthClientsResponse = OAuthClient[];

/**
 * [create-oauth-client]
 *
 * POST /oauth-clients. A client owned by the caller, for MCP connectors that
 * ask for a client ID and secret. Redirect URIs must be HTTPS, or HTTP to
 * localhost. The secret is in this response only.
 */
export const createOAuthClientSchema = z.object({
  name: z.string().trim().min(1).max(100),
  redirectUris: z.array(z.string().trim().url().max(190)).min(1).max(5),
});
export type CreateOAuthClientRequest = z.infer<typeof createOAuthClientSchema>;
export type CreateOAuthClientResponse = OAuthClientCreated;

/**
 * [delete-oauth-client]
 *
 * DELETE /oauth-clients/:id. Removes the client and its grants; its tokens
 * stop working at once. Owner or admin.
 */
export const deleteOAuthClientSchema = z.object({
  id: z.string().uuid(),
});
export type DeleteOAuthClientRequest = z.infer<typeof deleteOAuthClientSchema>;
export type DeleteOAuthClientResponse = void;
