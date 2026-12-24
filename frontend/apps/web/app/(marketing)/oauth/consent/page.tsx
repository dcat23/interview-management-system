import { OAuthConsent, OAuthNotice } from '@feature/atroui';
import { auth } from '@feature/auth/server';
import { BACKEND_PUBLIC_URL, getOAuthApp } from '@feature/backend/server';

interface Props {
  searchParams: Promise<{ client_id?: string | string[]; scope?: string | string[]; state?: string | string[] }>;
}

function single(value: string | string[] | undefined): string | null {
  return typeof value === 'string' && value ? value : null;
}

/**
 * The backend's consent page (Spring Authorization Server's consentPage):
 * it redirects here with `client_id`, `scope` and `state`. The forms post the
 * answer straight back to the backend's /oauth2/authorize.
 */
export default async function OAuthConsentPage({ searchParams }: Props) {
  const params = await searchParams;
  const clientId = single(params.client_id);
  const state = single(params.state);
  const scopes = (single(params.scope) ?? '').split(' ').filter(Boolean);

  if (!clientId || !state || scopes.length === 0) {
    return (
      <OAuthNotice title="Nothing to approve" action={{ href: '/', label: 'Back to IMS' }}>
        This page is part of connecting an AI app to IMS. Start from the app.
      </OAuthNotice>
    );
  }

  const [session, app] = await Promise.all([auth(), getOAuthApp({ clientId })]);

  return (
    <OAuthConsent
      authorizeUrl={`${BACKEND_PUBLIC_URL}/oauth2/authorize`}
      clientId={clientId}
      state={state}
      scopes={scopes}
      app={app.success ? (app.data ?? null) : null}
      email={session?.user?.email}
    />
  );
}
