import { ReactNode } from 'react';
import { redirect } from 'next/navigation';
import { auth } from '@feature/auth-v2/server';
import { AppHeader } from '@feature/atroui-v2';

interface Props {
  children: ReactNode;
}

export default async function AppLayout({ children }: Props) {
  const session = await auth();

  if (!session?.user?.role || session.error) {
    redirect('/login');
  }

  return (
    <div className="flex min-h-screen flex-col">
      <AppHeader email={session.user.email} role={session.user.role} />
      <main className="flex-1">
        <div className="mx-auto max-w-6xl px-4 py-8 md:px-6">{children}</div>
      </main>
    </div>
  );
}
