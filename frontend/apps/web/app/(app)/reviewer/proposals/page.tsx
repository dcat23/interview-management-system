import { redirect } from 'next/navigation';
import { auth } from '@feature/auth/server';
import { ProposalReviewList } from '@feature/atroui';

async function AppReviewerProposalsPage() {
  const session = await auth();

  if (session?.user?.role !== 'reviewer') {
    redirect('/login');
  }

  return <ProposalReviewList />;
}

export default AppReviewerProposalsPage;
