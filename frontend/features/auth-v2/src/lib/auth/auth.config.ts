import type { NextAuthConfig } from 'next-auth';
import { logout } from './backend';
import { authorized, jwt, redirect, session, signIn } from './callbacks';

// Shared NextAuth options; providers are added in ./index.ts. Server code only:
// the callbacks reach backend.ts.
// Cookies keep the Auth.js defaults (__Host-/__Secure- prefixes, `secure` over
// https). Outside Vercel, set AUTH_URL and AUTH_TRUST_HOST=true.
export const authConfig: NextAuthConfig = {
  pages: {
    signIn: '/login',
    error: '/login', // Error code passed in query string as ?error=
  },
  callbacks: {
    authorized,
    signIn,
    jwt,
    session,
    redirect,
  },
  events: {
    // Revoke the backend's access and refresh tokens
    async signOut(message) {
      const token = 'token' in message ? message.token : null;
      if (!token?.accessToken) return;
      try {
        await logout({
          accessToken: token.accessToken,
          refreshToken: token.refreshToken,
        });
      } catch (error) {
        console.error('[auth] Backend logout failed', error);
      }
    },
  },
  session: {
    strategy: 'jwt',
    // Keep this at most your backend's refresh token lifetime
    maxAge: 30 * 24 * 60 * 60,
  },
  providers: [],
};
