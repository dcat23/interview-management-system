// Client-safe entry: types, constants and 'use server' actions. The NextAuth
// instance, its config and getAccessToken() are server code, exported from
// server.ts.
export type { AuthError, JWT, Session, User } from './lib/types/next-auth';

export * from './lib/actions/auth.action';
export * from './lib/constants/oauth';
export * from './lib/constants/roles';
export * from './lib/types/auth';
