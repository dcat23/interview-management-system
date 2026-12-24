import { LoginForm } from '@feature/atroui';
import { safeOAuthNext } from '@feature/auth';

export default async function LoginPage({
  searchParams,
}: {
  searchParams: Promise<{ next?: string | string[] }>;
}) {
  const { next } = await searchParams;
  // Only the OAuth pages: signing in on the way to connect an MCP app.
  const redirectTo = safeOAuthNext(typeof next === 'string' ? next : null);

  return (
    <div className="relative flex min-h-[calc(100svh-4rem-1px)] flex-col items-center justify-center overflow-hidden px-4 py-16">
      <div
        aria-hidden
        className="pointer-events-none absolute inset-x-0 top-0 -z-10 h-[24rem] bg-gradient-to-b from-primary/10 via-transparent to-transparent"
      />

      <div className="w-full max-w-sm">
        <LoginForm
          redirectTo={redirectTo ?? undefined}
          description={redirectTo ? 'Sign in to connect an app to your account' : undefined}
        />
      </div>
    </div>
  );
}
