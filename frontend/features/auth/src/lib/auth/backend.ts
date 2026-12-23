import { defaultRole, type Role } from '@feature/base/server';
import { ApiError } from '@next-feature/client';
import api from '../config/client';
import type { LoginRequest } from '../types/auth';

/**
 * Calls to your backend's auth endpoints. Replace the stubs below: until
 * they're implemented, every sign-in is refused (login() and exchangeOAuth()
 * return null).
 *
 * Only the server runs this code (authorize() and the jwt callback), and
 * nothing it returns reaches the browser except what the session callback
 * exposes.
 *
 * These calls use this feature's unauthenticated client (lib/config/client.ts,
 * base URL BACKEND_API_URL, shared with @feature/backend's authorized
 * client).
 *
 * Don't call getAccessToken() from here, directly or through a client's
 * onAuthenticated: these calls obtain the tokens, so the session cookie
 * doesn't hold them yet. It throws when called from here (see runAuthFlow()
 * in tokens.ts); without that it would deadlock on its own refresh, or, when
 * someone signs in while signed in as another user, return that user's
 * token. Use the tokens these calls receive instead (see login()).
 */

/** What the sign-in form posts (loginSchema); validated by authorize() before login() */
export type BackendCredentials = LoginRequest;

export interface BackendTokens {
  accessToken: string;
  /** Omitted when the backend doesn't rotate refresh tokens */
  refreshToken?: string;
  /** Access token lifetime in seconds */
  expiresIn: number;
}

export interface BackendSession extends BackendTokens {
  user: {
    id: string;
    /** Every role the user holds */
    roles: Role[];
    /** The role view shown first */
    role: Role;
    name?: string | null;
    email?: string | null;
  };
}

/**
 * An OAuth/OIDC sign-in for the backend to verify itself. Never trust the
 * provider profile alone: send the provider's credential and let the backend
 * check it.
 */
export interface OAuthExchange {
  /** Provider id, e.g. 'google', 'github' */
  provider: string;
  /** The user's id at the provider */
  providerAccountId: string;
  /** OIDC providers (Google): verify the signature, issuer and audience */
  idToken?: string;
  /** OAuth-only providers (GitHub): fetch the identity from the provider's API with it */
  accessToken?: string;
}

export interface LoginContext {
  /** Client IP, forwarded so the backend can rate-limit login attempts */
  ip?: string;
}

/** POST /auth/login and /auth/refresh: `expiration` is the access token's expiry, epoch ms */
interface LoginResponse {
  accessToken: string;
  refreshToken: string;
  roles: Role[];
  expiration: number;
}

type RefreshResponse = Omit<LoginResponse, 'roles'>;

/** GET /auth/me */
interface MeResponse {
  id: string;
  name: string;
  email: string;
  roles: Role[];
  active: boolean;
  createdAt: string;
}

/** The backend sends an absolute expiry; NextAuth's token fields want a lifetime */
function toBackendTokens(response: RefreshResponse): BackendTokens {
  return {
    accessToken: response.accessToken,
    refreshToken: response.refreshToken,
    expiresIn: Math.max(
      0,
      Math.floor((response.expiration - Date.now()) / 1000),
    ),
  };
}

/**
 * Exchange credentials for a backend session. Returns null for invalid
 * credentials (401, or 400 for a payload the backend rejects); throws for
 * unexpected failures.
 *
 * /auth/login returns only the tokens and roles, so the profile (id, name)
 * comes from /auth/me, called with the token just received.
 */
export async function login(
  credentials: BackendCredentials,
  context: LoginContext,
): Promise<BackendSession | null> {
  let session: LoginResponse;
  try {
    session = await api.post<LoginResponse>('/auth/login', credentials, {
      headers: context.ip ? { 'X-Forwarded-For': context.ip } : undefined,
    });
  } catch (error) {
    const apiError = ApiError.of(error);
    if (apiError.isUnauthorized || apiError.status === 400) return null;
    throw error;
  }

  const me = await api.get<MeResponse>('/auth/me', {
    headers: { Authorization: `Bearer ${session.accessToken}` },
  });

  return {
    ...toBackendTokens(session),
    user: {
      id: me.id,
      roles: session.roles,
      role: defaultRole(session.roles) ?? session.roles[0],
      name: me.name,
      email: me.email,
    },
  };
}

/**
 * Exchange an OAuth/OIDC sign-in for a backend session. Return null to refuse
 * the sign-in (the user lands on the error page with ?error=AccessDenied);
 * throwing refuses it too.
 *
 * The backend decides which account the identity belongs to: link or create
 * accounts by an existing provider link or a verified email only (Google's
 * `email_verified`; GitHub's verified primary email from /user/emails).
 * Linking on an unverified email lets anyone who registers that address at
 * the provider take over the account.
 *
 * @example
 * import { ApiError } from '@next-feature/client';
 * import api from '../config/client';
 *
 * try {
 *   return await api.post<BackendSession>('/auth/oauth', input);
 * } catch (error) {
 *   if (ApiError.of(error).isUnauthorized) return null;
 *   throw error;
 * }
 */
export async function exchangeOAuth(
  input: OAuthExchange,
): Promise<BackendSession | null> {
  console.warn(
    `[auth] ${input.provider} sign-in refused: implement exchangeOAuth() in lib/auth/backend.ts, ` +
      'or remove the provider from lib/auth/index.ts',
  );
  return null;
}

/**
 * Exchange a refresh token for new tokens. The backend rotates refresh
 * tokens and rejects a used one with 401; ApiClient throws an ApiError for
 * it, which signs the user out (session `error: 'RefreshTokenError'`).
 */
export async function refresh(refreshToken: string): Promise<BackendTokens> {
  const response = await api.post<RefreshResponse>('/auth/refresh', {
    refreshToken,
  });
  return toBackendTokens(response);
}

/**
 * Revoke the backend tokens on sign-out (the signOut event in
 * auth.config.ts). Best effort: the session cookie is cleared either way.
 */
export async function logout(tokens: {
  accessToken: string;
  refreshToken?: string;
}): Promise<void> {
  await api.post('/auth/logout', undefined, {
    headers: { Authorization: `Bearer ${tokens.accessToken}` },
    params: tokens.refreshToken
      ? { refreshToken: tokens.refreshToken }
      : undefined,
  });
}
