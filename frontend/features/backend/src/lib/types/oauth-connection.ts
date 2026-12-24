import type { OAuthApp, OAuthConnection, OAuthHandoff } from '@feature/base/server';
import { z } from 'zod';

/**
 * [get-oauth-connections]
 *
 * GET /oauth-connections. Apps holding a live grant for the caller, most
 * recently used first. Admin and supporter roles.
 */
export type GetOAuthConnectionsResponse = OAuthConnection[];

/**
 * [disconnect-oauth-connection]
 *
 * DELETE /oauth-connections/:clientId. Deletes the caller's grants and
 * consent for the app; its tokens stop working at once.
 */
export const disconnectOAuthConnectionSchema = z.object({
  clientId: z.string().min(1).max(100),
});
export type DisconnectOAuthConnectionRequest = z.infer<typeof disconnectOAuthConnectionSchema>;
export type DisconnectOAuthConnectionResponse = void;

/**
 * [get-oauth-app]
 *
 * GET /oauth-apps/:clientId. The client the consent page asks about.
 */
export const getOAuthAppSchema = z.object({
  clientId: z.string().min(1).max(100),
});
export type GetOAuthAppRequest = z.infer<typeof getOAuthAppSchema>;
export type GetOAuthAppResponse = OAuthApp;

/**
 * [create-oauth-handoff]
 *
 * POST /oauth-handoffs. A single-use code (60 seconds) that signs the caller
 * in to the backend's OAuth session, in the browser that was sent here with
 * this request ID.
 */
export const OAUTH_REQUEST_ID = /^[A-Za-z0-9_-]{1,100}$/;
export const createOAuthHandoffSchema = z.object({
  request: z.string().regex(OAUTH_REQUEST_ID),
});
export type CreateOAuthHandoffRequest = z.infer<typeof createOAuthHandoffSchema>;
export type CreateOAuthHandoffResponse = OAuthHandoff;
