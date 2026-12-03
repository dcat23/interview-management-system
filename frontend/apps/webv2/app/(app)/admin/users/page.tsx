import { redirect } from 'next/navigation';
import { auth } from '@feature/auth-v2/server';
import { UsersTable } from '@feature/atroui-v2';

async function AppAdminUsersPage() {
  const session = await auth();

  if (session?.user?.role !== 'admin') {
    redirect('/login');
  }

  return <UsersTable currentUserEmail={session.user.email} />;
}

export default AppAdminUsersPage;
