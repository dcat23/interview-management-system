import { redirect } from 'next/navigation';
import { auth } from '@feature/auth/server';
import { getMe } from '@feature/backend/server';
import { getApiKeys, getOAuthClients } from '@feature/backend/server';
import {
  SettingsPanel,
  SETTINGS_SECTIONS,
  type SettingsSection,
} from '@feature/atroui';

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
  const [meResponse, apiKeysResponse, oauthClientsResponse] = await Promise.all([
    getMe(),
    getApiKeys(),
    getOAuthClients(),
  ]);

  if (!meResponse.success || !meResponse.data) {
    throw new Error(meResponse.message ?? 'Failed to load your profile');
  }

  return (
    <SettingsPanel
      me={meResponse.data}
      apiKeys={apiKeysResponse.success ? (apiKeysResponse.data ?? []) : []}
      oauthClients={oauthClientsResponse.success ? (oauthClientsResponse.data ?? []) : []}
      initialSection={toSection(section)}
    />
  );
}

export default AppSupporterSettingsPage;
