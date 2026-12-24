'use client';

import { useState, useTransition } from 'react';
import { useRouter } from 'next/navigation';
import { Loader2 } from 'lucide-react';
import { toast } from 'sonner';

import { disconnectOAuthConnectionAction } from '@feature/backend';
import type { OAuthConnection } from '@feature/base/server';
import { cn } from '../../lib/ui/utils';
import { formatDate, ghostButtonClass, stampClass } from './settings-fields';

interface Props {
  connections: OAuthConnection[];
}

/**
 * Apps (MCP connectors such as Claude and ChatGPT) the user has connected
 * over OAuth. Disconnecting deletes the user's grants and consent for the app:
 * its tokens stop working at once, and connecting again asks for consent.
 */
export function ConnectedAppSettings({ connections }: Props) {
  const router = useRouter();
  const [refreshing, startRefresh] = useTransition();
  const [confirmId, setConfirmId] = useState<string | null>(null);
  const [disconnectingId, setDisconnectingId] = useState<string | null>(null);

  const onDisconnect = async (clientId: string) => {
    setDisconnectingId(clientId);
    const result = await disconnectOAuthConnectionAction({ clientId });
    setDisconnectingId(null);
    setConfirmId(null);

    if (!result.success) {
      toast.error(result.message ?? 'Could not disconnect the app');
      return;
    }

    toast.success('App disconnected — its access ends now');
    startRefresh(() => router.refresh());
  };

  return (
    <section className="flex flex-col gap-8">
      <div>
        <p className={stampClass}>Connected apps</p>
        <h2 className="mt-3 text-2xl font-medium tracking-tight text-foreground">
          Apps with access
        </h2>
        <p className="mt-2 max-w-lg text-sm text-muted-foreground">
          Connectors you signed in to with your account, such as Claude or ChatGPT. Each acts as
          your AI agent through the MCP tools. Disconnect one to end its access at once; connecting
          again asks for your approval.
        </p>
      </div>

      <div>
        <div className="flex items-baseline justify-between gap-3">
          <p className={stampClass}>Your apps</p>
          <p className="inline-flex items-center gap-1.5 font-mono text-[11px] tabular-nums text-muted-foreground">
            {refreshing ? <Loader2 className="size-3 animate-spin" aria-hidden /> : null}
            {connections.length} connected
          </p>
        </div>

        {connections.length === 0 ? (
          <p className="mt-4 border-y border-border py-6 text-sm text-muted-foreground">
            No apps connected. Add IMS&apos;s MCP URL as a connector in your AI app, then sign in
            when it asks.
          </p>
        ) : (
          <ul className="mt-4 divide-y divide-border border-y border-border">
            {connections.map((connection) => {
              const confirming = confirmId === connection.clientId;
              const busy = disconnectingId === connection.clientId;
              return (
                <li
                  key={connection.clientId}
                  className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="size-1.5 shrink-0 rounded-full bg-primary" aria-hidden />
                      <span className="truncate text-sm font-medium text-foreground">
                        {connection.name}
                      </span>
                      {connection.preRegistered ? (
                        <span className="shrink-0 border border-border px-1.5 font-mono text-[10px] uppercase text-muted-foreground">
                          Your client
                        </span>
                      ) : null}
                    </div>
                    <p className="mt-1 truncate pl-3.5 text-xs text-muted-foreground">
                      Connected {formatDate(connection.connectedAt)}
                      {' · '}
                      Last active {formatDate(connection.lastTokenAt)}
                      {' · '}
                      <span className="font-mono">{connection.scopes.join(' ')}</span>
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-1 pl-3.5 sm:pl-0">
                    {confirming ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setConfirmId(null)}
                          disabled={busy}
                          className={ghostButtonClass}
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          onClick={() => onDisconnect(connection.clientId)}
                          disabled={busy}
                          className="inline-flex h-10 items-center gap-1.5 px-3 text-sm font-medium text-destructive disabled:opacity-40"
                        >
                          {busy ? <Loader2 className="size-3.5 animate-spin" aria-hidden /> : null}
                          Confirm disconnect
                        </button>
                      </>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setConfirmId(connection.clientId)}
                        className={cn(ghostButtonClass, 'hover:text-destructive')}
                      >
                        Disconnect
                      </button>
                    )}
                  </div>
                </li>
              );
            })}
          </ul>
        )}
      </div>
    </section>
  );
}
