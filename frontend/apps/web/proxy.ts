import { NextResponse } from 'next/server';
import { ROLE_HOME, safeOAuthNext, type Role } from '@feature/auth';
import { auth } from '@feature/auth/server';

// Reads the session and runs the jwt callback, so an expired access token is
// refreshed (and the cookie saved) before the request reaches server
// components. The proxy runs on the Node.js runtime, so it can use the auth
// feature's server entry.
//
// Routes each role to its home (ROLE_HOME): signed-out users to /login,
// signed-in users away from /login and out of other roles' sections.
// /oauth/* (MCP connector sign-in and consent) is open to any signed-in role:
// the backend decides who may connect. Signed out, it goes to /login with
// `next` set, and /login returns there after sign-in.
// Still check auth() in server actions, route handlers and data access:
// the proxy only covers the routes the matcher below includes.
export const proxy = auth((request) => {
  const { pathname } = request.nextUrl;

  if (pathname.startsWith('/api')) {
    return NextResponse.next();
  }

  const role = request.auth?.user?.role as Role | undefined;
  // Set by the jwt() callback when a refresh attempt fails against an old
  // or invalid refresh token: the access token on file is dead even though
  // the session cookie is still present, so route as unauthenticated.
  const signedIn = !!role && !request.auth?.error;

  if (pathname === '/login') {
    if (!signedIn) return NextResponse.next();
    const next = safeOAuthNext(request.nextUrl.searchParams.get('next'));
    return NextResponse.redirect(new URL(next ?? ROLE_HOME[role], request.url));
  }

  if (pathname.startsWith('/oauth/')) {
    if (signedIn) return NextResponse.next();
    const login = new URL('/login', request.url);
    login.searchParams.set('next', `${pathname}${request.nextUrl.search}`);
    return NextResponse.redirect(login);
  }

  if (pathname === '/') {
    return NextResponse.redirect(
      new URL(signedIn ? ROLE_HOME[role] : '/login', request.url),
    );
  }

  if (!signedIn) {
    return NextResponse.redirect(new URL('/login', request.url));
  }

  const home = ROLE_HOME[role];
  if (!pathname.startsWith(home)) {
    return NextResponse.redirect(new URL(home, request.url));
  }

  return NextResponse.next();
});

export const config = {
  matcher: [
    // Skip Next.js internals, the health probes (/api/health, /api/ready) and
    // all static files, unless found in search params
    '/((?!_next|api/(?:health|ready)(?:/|$)|[^?]*\\.(?:html?|css|js(?!on)|jpe?g|webp|png|gif|svg|ttf|woff2?|ico|csv|docx?|xlsx?|zip|webmanifest)).*)',
    // Always run for API routes, except the health probes
    '/(api/(?!(?:health|ready)(?:/|$)).*)',
  ],
};
