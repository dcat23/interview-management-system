import { NextResponse } from 'next/server';
import { ROLE_HOME, type Role } from '@feature/auth-v2';
import { auth } from '@feature/auth-v2/server';

// Reads the session and runs the jwt callback, so an expired access token is
// refreshed (and the cookie saved) before the request reaches server
// components. The proxy runs on the Node.js runtime, so it can use the auth
// feature's server entry.
//
// Routes each role to its home (ROLE_HOME): signed-out users to /login,
// signed-in users away from /login and out of other roles' sections.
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
    return signedIn
      ? NextResponse.redirect(new URL(ROLE_HOME[role], request.url))
      : NextResponse.next();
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
