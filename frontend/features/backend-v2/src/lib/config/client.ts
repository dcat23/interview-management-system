import 'server-only';

import { getAccessToken } from '@feature/auth/server';
import { ApiClient } from '@next-feature/client/server';
import { BACKEND_API_URL } from './env';

/**
 * API clients for this project, one named export per client. Add another with
 *   nx g next-feature:client-config <name> -p backend-v2
 * The first client is also the default export, which actions import.
 *
 * Calls that obtain the tokens (login, refresh) use @feature/auth's own
 * unauthenticated client instead: getAccessToken() throws inside them.
 */

/**
 * [api]
 * next-feature@0.2.4
 * December 3rd 2026, 5:28:34 pm
 */
export const api = new ApiClient({
  baseURL: BACKEND_API_URL,
  userAgent: 'backend-v2',
  // Attach the signed-in user's backend token (server-side only)
  onAuthenticated: async (config) => {
    const token = await getAccessToken();
    if (token) config.headers.Authorization = `Bearer ${token}`;
  },
});

export default api;
