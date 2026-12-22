import type { DefaultSession, DefaultUser, Session, User } from 'next-auth';
import type { DefaultJWT, JWT } from 'next-auth/jwt';
import type { Role } from '@feature/base/server';

/** Set on the session when the backend refused to refresh the tokens: sign in again */
export type AuthError = 'RefreshTokenError';

declare module 'next-auth' {
  /**
   * What the browser sees (useSession(), /api/auth/session).
   * Never add backend tokens here: read them on the server with getAccessToken().
   */
  interface Session extends DefaultSession {
    // Listed explicitly: DefaultSession['user'] is the augmented User below,
    // which carries the backend tokens
    user: {
      id: string;
      /** Every role the user holds, from the backend at sign-in */
      roles: Role[];
      /** The role view shown: pages and the proxy go by this one. One of `roles`. */
      role: Role;
      name?: string | null;
      email?: string | null;
      image?: string | null;
    };
    error?: AuthError;
  }

  /** Returned by authorize() or the signIn exchange; only seen by the jwt callback at sign-in */
  interface User extends DefaultUser {
    roles?: Role[];
    role?: Role;
    accessToken?: string;
    refreshToken?: string;
    /** Epoch ms */
    accessTokenExpires?: number;
  }
}

declare module 'next-auth/jwt' {
  /** Stored encrypted in the session cookie; server-side only */
  interface JWT extends DefaultJWT {
    roles?: Role[];
    role?: Role;
    accessToken?: string;
    refreshToken?: string;
    /** Epoch ms */
    accessTokenExpires?: number;
    error?: AuthError;
  }
}

export type { JWT, Session, User };
