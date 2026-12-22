import type { Account, NextAuthConfig } from 'next-auth';
import type { JWT } from 'next-auth/jwt';
import type { Role } from '@feature/base/server';
import { exchangeOAuth } from './backend';
import {
  isAccessTokenValid,
  refreshAccessToken,
  runAuthFlow,
  toTokenFields,
} from './tokens';

type Callbacks = NonNullable<NextAuthConfig['callbacks']>;

/** Sessions from before multiple roles carry only `role` */
function rolesOf(token: JWT): Role[] {
  return token.roles ?? (token.role ? [token.role] : []);
}

/** OAuth/OIDC sign-ins; Credentials users already went through login() */
const isProviderSignIn = (
  account: Account | null | undefined,
): account is Account => !!account && account.type !== 'credentials';

/**
 * OAuth/OIDC sign-ins are exchanged with the backend before they're allowed:
 * the user gets the backend's id, role and tokens, like a Credentials user.
 * Returning false refuses the sign-in (?error=AccessDenied).
 */
export const signIn: Callbacks['signIn'] = async ({ user, account }) => {
  if (!isProviderSignIn(account)) return true;

  let result;
  try {
    result = await runAuthFlow('login', () =>
      exchangeOAuth({
        provider: account.provider,
        providerAccountId: account.providerAccountId,
        idToken: account.id_token,
        accessToken: account.access_token,
      }),
    );
  } catch (error) {
    console.error(`[auth] ${account.provider} sign-in exchange failed`, error);
    return false;
  }
  if (!result) return false;

  // next-auth passes this same user object to the jwt callback
  Object.assign(user, { ...result.user, ...toTokenFields(result) });
  return true;
};

/**
 * Runs on sign-in and whenever the session is read. The returned token is
 * stored encrypted in the session cookie (AUTH_SECRET) and never sent to
 * the browser as-is: the session callback decides what is.
 */
export const jwt: Callbacks['jwt'] = async ({
  token,
  user,
  account,
  trigger,
  session: update,
}) => {
  // Sign-in: `user` is what authorize() or the signIn exchange returned
  if (user) {
    // Never create a session for a provider sign-in the backend didn't
    // exchange (e.g. if the signIn callback's user changes stopped reaching here)
    if (isProviderSignIn(account) && !user.accessToken) return null;
    return {
      ...token,
      sub: user.id ?? token.sub,
      roles: user.roles,
      role: user.role,
      accessToken: user.accessToken,
      refreshToken: user.refreshToken,
      accessTokenExpires: user.accessTokenExpires,
      error: undefined,
    };
  }

  if (trigger === 'update') {
    // update(data) passes client-controlled `session` data here. Never copy
    // it into the token as-is: whitelist the fields users may change
    // themselves, and never the roles or tokens. The role view may change,
    // but only to a role the backend granted at sign-in.
    const requested = (update as { user?: { role?: unknown } } | undefined)?.user?.role;
    const roles = rolesOf(token);
    if (typeof requested === 'string' && roles.includes(requested as Role)) {
      token = { ...token, role: requested as Role };
    }
  }

  // A failed refresh stays failed until the user signs in again
  if (token.error) return token;

  // No backend tokens: nothing to refresh
  if (!token.refreshToken && !token.accessToken) return token;

  if (isAccessTokenValid(token)) return token;

  return refreshAccessToken(token);
};

/**
 * What the browser sees (useSession(), /api/auth/session). Keep backend
 * tokens out: server code reads them with getAccessToken().
 */
export const session: Callbacks['session'] = async ({ session, token }) => {
  if (token.sub) session.user.id = token.sub;
  if (token.role) session.user.role = token.role;
  session.user.roles = rolesOf(token);
  if (token.error) session.error = token.error;
  return session;
};

export const redirect: Callbacks['redirect'] = async ({ url, baseUrl }) => {
  // Allows relative callback URLs
  if (url.startsWith('/')) return `${baseUrl}${url}`;
  // Allows callback URLs on the same origin
  try {
    if (new URL(url).origin === baseUrl) return url;
  } catch {
    // Malformed URL: fall back to the base URL
  }
  return baseUrl;
};

/**
 * Route protection in the proxy (proxy.ts / middleware.ts). It only covers
 * the routes the proxy matches: server actions, route handlers and data
 * access must still check auth() themselves.
 */
export const authorized: Callbacks['authorized'] = ({ auth }) => {
  return !!auth?.user && !auth.error;
};
