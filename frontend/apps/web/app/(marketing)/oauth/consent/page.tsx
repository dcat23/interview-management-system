import { OAuthConsent, OAuthNotice } from '@feature/atroui';
import { auth } from '@feature/auth/server';
import { getOAuthApp } from '@feature/backend/server';

interface Props {
  searchParams: Promise<{ client_id?: string | string[]; scope?: string | string[]; state?: string | string[] }>;
}

function single(value: string | string[] | undefined): string | null {
  return typeof value === 'string' && value ? value : null;
}

/**
 * The backend's consent page (Spring Authorization Server's consentPage):
 * it redirects here with `client_id`, `scope` and `state`. The forms post the
 * answer straight back to the backend's /oauth2/authorize, at the URL the
 * backend gives (its public URL, where the browser's OAuth session is).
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

  if (!app.success || !app.data) {
    return (
      <OAuthNotice title="Couldn't load this request" action={{ href: '/', label: 'Back to IMS' }}>
        IMS couldn&apos;t find the app asking for access. Start again from the app.
      </OAuthNotice>
    );
  }

  return (
    <OAuthConsent
      authorizeUrl={app.data.authorizeUrl}
      clientId={clientId}
      state={state}
      scopes={scopes}
      app={app.data}
      email={session?.user?.email}
    />
  );
}
