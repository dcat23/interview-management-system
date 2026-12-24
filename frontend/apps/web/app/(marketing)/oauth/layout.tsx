import type { ReactNode } from 'react';

// MCP connector sign-in and consent: the backend's /oauth2/authorize sends the
// browser here (proxy.ts sends signed-out users through /login first).
export default function OAuthLayout({ children }: { children: ReactNode }) {
  return (
    <div className="relative flex min-h-[calc(100svh-4rem-1px)] flex-col items-center justify-center overflow-hidden px-4 py-16">
      <div
        aria-hidden
        className="pointer-events-none absolute inset-x-0 top-0 -z-10 h-[24rem] bg-gradient-to-b from-primary/10 via-transparent to-transparent"
      />
      <div className="w-full max-w-md">{children}</div>
    </div>
  );
}
