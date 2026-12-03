import 'server-only';

import { ApiClient } from '@next-feature/client/server';
import { BACKEND_API_URL } from './env';

/**
 * API clients for this project, one named export per client. Add another with
 *   nx g next-feature:client-config <name> -p auth-v2
 * The first client is also the default export, which actions import.
 */

/**
 * [api]
 * next-feature@0.2.4
 * December 3rd 2026, 2:03:57 pm
 */
export const api = new ApiClient({
  baseURL: BACKEND_API_URL,
  userAgent: 'auth-v2',
});

export default api;
