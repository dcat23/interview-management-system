import { redirect } from 'next/navigation';
import { auth } from '@feature/auth-v2/server';
import { getMe } from '@feature/backend-v2/server';
import { getApiKeys } from '@feature/backend/server';
import {
  SettingsPanel,
  SETTINGS_SECTIONS,
  type SettingsSection,
} from '@feature/atroui-v2';

interface Props {
  searchParams: Promise<{ section?: string }>;
}

function toSection(value: string | undefined): SettingsSection {
  return SETTINGS_SECTIONS.find((s) => s.id === value)?.id ?? 'profile';
}

async function AppSupporterSettingsPage(props: Props) {
  const session = await auth();

  if (session?.user?.role !== 'supporter' || session.error) {
    redirect('/login');
  }

  const { section } = await props.searchParams;
  const [meResponse, apiKeysResponse] = await Promise.all([
    getMe(),
    getApiKeys(),
  ]);

  if (!meResponse.success || !meResponse.data) {
    throw new Error(meResponse.message ?? 'Failed to load your profile');
  }

  return (
    <SettingsPanel
      me={meResponse.data}
      apiKeys={apiKeysResponse.success ? (apiKeysResponse.data ?? []) : []}
      initialSection={toSection(section)}
    />
  );
}

export default AppSupporterSettingsPage;
