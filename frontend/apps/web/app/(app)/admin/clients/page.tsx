import { redirect } from 'next/navigation';
import { auth } from '@feature/auth/server';
import { ClientNameModesTable } from '@feature/atroui';

async function AppAdminClientsPage() {
  const session = await auth();

  if (session?.user?.role !== 'admin') {
    redirect('/login');
  }

  return <ClientNameModesTable />;
}

export default AppAdminClientsPage;
