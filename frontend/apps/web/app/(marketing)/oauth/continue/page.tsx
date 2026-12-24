import { redirect } from 'next/navigation';
import { OAuthNotice } from '@feature/atroui';
import { ROLE_HOME, type Role } from '@feature/auth';
import { auth } from '@feature/auth/server';
import { createOAuthHandoff } from '@feature/backend/server';

interface Props {
  searchParams: Promise<{ request?: string | string[]; error?: string | string[] }>;
}

/**
 * The backend's /oauth2/authorize sends a signed-out browser here with a
 * request ID (`request`). The user is signed in to the web app (proxy.ts
 * makes sure), so ask the backend for a handoff code for that request and send
 * the browser back to /oauth2/handoff, which signs its OAuth session in and
 * resumes the connector's request. The backend gives the handoff URL on its own
 * public URL: the browser must return to the host whose session started the
 * sign-in, which BACKEND_API_URL need not be. The backend comes back here with
 * `error=expired` when a code is refused.
 */
export default async function OAuthContinuePage({ searchParams }: Props) {
  const { request, error } = await searchParams;
  const session = await auth();
  const role = session?.user?.role as Role | undefined;
  const home = { href: role ? ROLE_HOME[role] : '/', label: 'Back to IMS' };

  if (error) {
    return (
      <OAuthNotice title="That sign-in has expired" action={home}>
        Start again from your AI app: connect IMS once more and sign in when it asks.
      </OAuthNotice>
    );
  }

  if (typeof request !== 'string' || !request) {
    return (
      <OAuthNotice title="Nothing to continue" action={home}>
        This page is part of connecting an AI app to IMS. Start from the app.
      </OAuthNotice>
    );
  }

  const handoff = await createOAuthHandoff({ request });
  if (!handoff.success || !handoff.data) {
    if (handoff.error?.status === 403) {
      return (
        <OAuthNotice title="Your account can't connect apps" action={home}>
          Only admins and supporters can connect AI apps to IMS.
        </OAuthNotice>
      );
    }
    return (
      <OAuthNotice title="Couldn't continue" action={home}>
        Something went wrong handing your sign-in to IMS. Start again from your AI app.
      </OAuthNotice>
    );
  }

  redirect(handoff.data.handoffUrl);
}
