import { redirect } from 'next/navigation';
import { auth } from '@feature/auth-v2/server';
import { getMe } from '@feature/backend-v2/server';
import { SettingsPanel, MARKETER_SETTINGS_SECTIONS } from '@feature/atroui-v2';

async function AppMarketerSettingsPage() {
  const session = await auth();

  if (session?.user?.role !== 'marketer' || session.error) {
    redirect('/login');
  }

  const meResponse = await getMe();

  if (!meResponse.success || !meResponse.data) {
    throw new Error(meResponse.message ?? 'Failed to load your profile');
  }

  // Profile is the only section marketers get, so there's no ?section= to read.
  return (
    <SettingsPanel
      me={meResponse.data}
      initialSection="profile"
      sections={MARKETER_SETTINGS_SECTIONS}
    />
  );
}

export default AppMarketerSettingsPage;
