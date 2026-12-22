import NextAuth, { NextAuthResult } from 'next-auth';
import CredentialsProvider from 'next-auth/providers/credentials';
import { authConfig } from './auth.config';
import { login } from './backend';
import { loginSchema } from '../types/auth';
import { runAuthFlow, toTokenFields } from './tokens';

const nextAuth: NextAuthResult = NextAuth({
  ...authConfig,
  providers: [
    // Credentials only: the backend has no OAuth exchange endpoint yet. To add
    // GitHub/Google, implement exchangeOAuth() in backend.ts first.
    CredentialsProvider({
      name: 'Credentials',
      credentials: {
        email: { label: 'Email', type: 'email' },
        password: { label: 'Password', type: 'password' },
      },
      // Return null for any rejected sign-in, without saying why (e.g. whether
      // the email exists). For a specific, non-sensitive reason, throw a
      // subclass of CredentialsSignin with a `code` (shown in the URL).
      async authorize(credentials, request) {
        const parsed = loginSchema.safeParse(credentials);
        if (!parsed.success) return null;

        const ip = request.headers
          .get('x-forwarded-for')
          ?.split(',')[0]
          ?.trim();
        const result = await runAuthFlow('login', () =>
          login(parsed.data, { ip }),
        );
        if (!result) return null;

        return {
          ...result.user,
          ...toTokenFields(result),
        };
      },
    }),
  ],
});

export const auth: NextAuthResult['auth'] = nextAuth.auth;
export const handlers: NextAuthResult['handlers'] = nextAuth.handlers;
export const signIn: NextAuthResult['signIn'] = nextAuth.signIn;
export const signOut: NextAuthResult['signOut'] = nextAuth.signOut;
/** Server-side session update; the jwt callback decides what it may change */
export const updateSession: NextAuthResult['unstable_update'] = nextAuth.unstable_update;
