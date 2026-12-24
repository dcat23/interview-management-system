import { ShieldCheck } from 'lucide-react';
import type { OAuthApp } from '@feature/base/server';
import { Button } from '../ui/common/button';
import { Card, CardContent, CardDescription, CardFooter, CardHeader, CardTitle } from '../ui/common/card';
import { PROJECT_NAME } from '../../lib/constants/metadata';

/** What each scope lets the app do, in the user's terms. */
const SCOPE_DESCRIPTIONS: Record<string, string> = {
  mcp: `Use ${PROJECT_NAME}'s MCP tools as your AI agent: search candidates, clients, sessions and questions, and propose or link questions for sessions. It can't manage API keys, OAuth clients or users.`,
};

interface Props {
  /** The backend's /oauth2/authorize, as the browser reaches it. */
  authorizeUrl: string;
  clientId: string;
  state: string;
  scopes: string[];
  /** Null when the backend could not describe the client; the client ID is shown instead. */
  app: OAuthApp | null;
  email?: string | null;
}

/**
 * Consent for an MCP connector. Both buttons post straight to the backend's
 * /oauth2/authorize, in the browser's OAuth session there: Allow with the
 * scopes, Deny without, which sends the app access_denied. Plain forms, no
 * client JavaScript.
 */
export function OAuthConsent({ authorizeUrl, clientId, state, scopes, app, email }: Props) {
  const name = app?.name ?? clientId;

  return (
    <Card>
      <CardHeader className="items-center text-center">
        <div className="mx-auto mb-2 flex size-10 items-center justify-center rounded-full bg-primary/15 text-primary">
          <ShieldCheck className="size-5" aria-hidden />
        </div>
        <CardTitle className="text-xl">Connect {name}?</CardTitle>
        <CardDescription>
          {name} wants access to your {PROJECT_NAME} account
          {email ? (
            <>
              {' '}
              (<span className="font-medium text-foreground">{email}</span>)
            </>
          ) : null}
          .
        </CardDescription>
      </CardHeader>
      <CardContent className="flex flex-col gap-4 text-sm">
        <ul className="flex flex-col gap-2">
          {scopes.map((scope) => (
            <li key={scope} className="border border-border p-3 text-muted-foreground">
              {SCOPE_DESCRIPTIONS[scope] ?? scope}
            </li>
          ))}
        </ul>
        {app?.redirectHosts.length ? (
          <p className="text-xs text-muted-foreground">
            You&apos;ll return to{' '}
            <span className="font-mono text-foreground">{app.redirectHosts.join(', ')}</span>.{' '}
            {app.preRegistered
              ? 'You created this client in Settings.'
              : 'The app named itself: connect only if you started this from it.'}
          </p>
        ) : null}
        <p className="text-xs text-muted-foreground">
          Disconnect it any time in Settings, Connected apps.
        </p>
      </CardContent>
      <CardFooter className="flex justify-end gap-2">
        <form method="post" action={authorizeUrl}>
          <input type="hidden" name="client_id" value={clientId} />
          <input type="hidden" name="state" value={state} />
          <Button type="submit" variant="outline">
            Deny
          </Button>
        </form>
        <form method="post" action={authorizeUrl}>
          <input type="hidden" name="client_id" value={clientId} />
          <input type="hidden" name="state" value={state} />
          {scopes.map((scope) => (
            <input key={scope} type="hidden" name="scope" value={scope} />
          ))}
          <Button type="submit">Allow</Button>
        </form>
      </CardFooter>
    </Card>
  );
}
