'use server';

import { disconnectOAuthConnection } from './oauth-connection';
import { type DisconnectOAuthConnectionRequest } from '../types/oauth-connection';

/**
 * [disconnect-oauth-connection]
 */
export async function disconnectOAuthConnectionAction(options: DisconnectOAuthConnectionRequest) {
  return disconnectOAuthConnection(options);
}
