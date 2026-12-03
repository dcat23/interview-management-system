import { redirect } from 'next/navigation';
import { auth } from '@feature/auth-v2/server';
import {
  AwaitingDecision,
  MarketerHeader,
  MarketerKpis,
  RecentProcesses,
  StalledProcesses,
  UpcomingSessions,
} from '@feature/atroui-v2';

export default async function MarketerPage() {
  const session = await auth();

  if (session?.user?.role !== 'marketer') {
    redirect('/login');
  }

  return (
    <div className="flex flex-col gap-6">
      <MarketerHeader marketerId={session.user.id} name={session.user.name} />
      <MarketerKpis />
      <AwaitingDecision />
      <UpcomingSessions />
      <StalledProcesses />
      <RecentProcesses />
    </div>
  );
}
