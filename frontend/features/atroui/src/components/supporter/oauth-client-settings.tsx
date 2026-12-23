'use client';

import { useState, useTransition, type FormEvent } from 'react';
import { useRouter } from 'next/navigation';
import { AnimatePresence, motion, useReducedMotion } from 'motion/react';
import { Check, Copy, Loader2, Plus, ShieldCheck } from 'lucide-react';
import { toast } from 'sonner';

import { createOAuthClientAction, deleteOAuthClientAction } from '@feature/backend';
import type { OAuthClient, OAuthClientCreated } from '@feature/base/server';
import { cn } from '../../lib/ui/utils';
import {
  fieldInputClass,
  fieldLabelClass,
  formatDate,
  ghostButtonClass,
  primaryButtonClass,
  stampClass,
} from './settings-fields';

interface CopyFieldProps {
  label: string;
  hint?: string;
  value: string;
}

function CopyField({ label, hint, value }: CopyFieldProps) {
  const [copied, setCopied] = useState(false);

  const copy = async () => {
    try {
      await navigator.clipboard.writeText(value);
      setCopied(true);
      setTimeout(() => setCopied(false), 1500);
    } catch {
      toast.error('Copy failed — select the value and copy it manually');
    }
  };

  return (
    <div className="space-y-1.5">
      <div className="flex items-baseline justify-between gap-3">
        <span className={fieldLabelClass}>{label}</span>
        {hint ? <span className="text-[11px] text-muted-foreground">{hint}</span> : null}
      </div>
      <div className="flex">
        <input
          readOnly
          value={value}
          onFocus={(e) => e.currentTarget.select()}
          className={cn(fieldInputClass, 'font-mono text-xs sm:text-xs')}
        />
        <button
          type="button"
          onClick={copy}
          aria-label={`Copy ${label}`}
          className="flex size-11 shrink-0 items-center justify-center border border-l-0 border-border text-muted-foreground transition-colors hover:text-foreground"
        >
          {copied ? <Check className="size-4" aria-hidden /> : <Copy className="size-4" aria-hidden />}
        </button>
      </div>
    </div>
  );
}

/** One URL per line; blank lines ignored. */
function parseRedirectUris(value: string): string[] {
  return value
    .split(/\r?\n/)
    .map((line) => line.trim())
    .filter(Boolean);
}

function invalidRedirectUri(uris: string[]): string | null {
  for (const uri of uris) {
    try {
      const url = new URL(uri);
      const loopback = ['localhost', '127.0.0.1', '[::1]'].includes(url.hostname);
      if (url.hash || !(url.protocol === 'https:' || (url.protocol === 'http:' && loopback))) {
        return uri;
      }
    } catch {
      return uri;
    }
  }
  return null;
}

interface Props {
  clients: OAuthClient[];
  // Owned by the parent so the one-time reveal survives switching sections,
  // which unmounts this component.
  created: OAuthClientCreated | null;
  onCreatedChange: (created: OAuthClientCreated | null) => void;
}

/**
 * Pre-registered OAuth clients, for MCP connectors that ask for a client ID and
 * secret. Connectors that register themselves (Claude, ChatGPT) need nothing
 * here: adding IMS's MCP URL is enough, and they sign in through IMS.
 */
export function OAuthClientSettings({ clients, created, onCreatedChange }: Props) {
  const router = useRouter();
  const reduce = useReducedMotion();
  const [refreshing, startRefresh] = useTransition();
  const [name, setName] = useState('');
  const [redirectUris, setRedirectUris] = useState('');
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirmId, setConfirmId] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);

  const refresh = () => startRefresh(() => router.refresh());

  const onCreate = async (e: FormEvent) => {
    e.preventDefault();
    const uris = parseRedirectUris(redirectUris);
    if (!name.trim() || uris.length === 0) return;

    const invalid = invalidRedirectUri(uris);
    if (invalid) {
      setError(`Redirect URLs must be HTTPS, or HTTP to localhost: ${invalid}`);
      return;
    }
    if (uris.length > 5) {
      setError('At most 5 redirect URLs.');
      return;
    }

    setCreating(true);
    setError(null);
    const result = await createOAuthClientAction({ name: name.trim(), redirectUris: uris });
    setCreating(false);

    if (!result.success || !result.data) {
      setError(result.message ?? 'Could not create the client. Try again.');
      return;
    }

    onCreatedChange(result.data);
    setName('');
    setRedirectUris('');
    refresh();
  };

  const onDelete = async (id: string) => {
    setDeletingId(id);
    const result = await deleteOAuthClientAction({ id });
    setDeletingId(null);
    setConfirmId(null);

    if (!result.success) {
      toast.error(result.message ?? 'Could not delete the client');
      return;
    }

    toast.success('Client deleted — its agents are signed out');
    if (created?.id === id) onCreatedChange(null);
    refresh();
  };

  const sorted = [...clients].sort((a, b) => b.createdAt.localeCompare(a.createdAt));

  return (
    <section className="flex flex-col gap-8">
      <div>
        <p className={stampClass}>OAuth clients</p>
        <h2 className="mt-3 text-2xl font-medium tracking-tight text-foreground">
          Connector sign-in
        </h2>
        <p className="mt-2 max-w-lg text-sm text-muted-foreground">
          Connectors such as Claude and ChatGPT sign in to IMS on their own: add IMS&apos;s MCP
          URL, then sign in and approve. Create a client here only for a connector that asks for a
          client ID and secret. Only you can sign in through it, and the secret is shown once.
        </p>
      </div>

      <AnimatePresence mode="wait" initial={false}>
        {created ? (
          <motion.div
            key="created"
            className="space-y-4 border border-primary/40 bg-primary/5 p-5"
            initial={reduce ? false : { opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduce ? undefined : { opacity: 0, y: -8 }}
            transition={{ duration: 0.22, ease: [0.32, 0.72, 0, 1] }}
          >
            <div className="flex items-start gap-3">
              <div className="flex size-9 shrink-0 items-center justify-center rounded-full bg-primary/15 text-primary">
                <ShieldCheck className="size-4" aria-hidden />
              </div>
              <div>
                <p className="text-sm font-medium text-foreground">{created.name} is ready</p>
                <p className="mt-0.5 text-xs text-muted-foreground">
                  Copy the secret now — it won&apos;t be shown again.
                </p>
              </div>
            </div>
            <CopyField label="MCP server URL" value={`${created.authorizationServer}/mcp/sse`} />
            <CopyField label="Client ID" value={created.clientId} />
            <CopyField label="Client secret" hint="Shown once" value={created.clientSecret} />
            <CopyField
              label="Authorization server"
              hint="If the connector asks for it"
              value={created.authorizationServer}
            />
            <div className="flex justify-end">
              <button type="button" onClick={() => onCreatedChange(null)} className={ghostButtonClass}>
                <Check className="size-3.5" aria-hidden />
                I&apos;ve saved it
              </button>
            </div>
          </motion.div>
        ) : (
          <motion.form
            key="create"
            onSubmit={onCreate}
            className="space-y-4"
            initial={reduce ? false : { opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduce ? undefined : { opacity: 0, y: -8 }}
            transition={{ duration: 0.22, ease: [0.32, 0.72, 0, 1] }}
          >
            <label className="block space-y-1.5">
              <span className={fieldLabelClass}>Client name</span>
              <input
                required
                value={name}
                onChange={(e) => setName(e.target.value)}
                placeholder="e.g. My research agent"
                maxLength={100}
                className={fieldInputClass}
              />
            </label>
            <label className="block space-y-1.5">
              <span className={fieldLabelClass}>Redirect URLs</span>
              <textarea
                required
                value={redirectUris}
                onChange={(e) => setRedirectUris(e.target.value)}
                placeholder="https://agent.example.com/oauth/callback"
                rows={3}
                className={cn(fieldInputClass, 'h-auto py-2.5 font-mono text-xs sm:text-xs')}
              />
              <span className="block text-[11px] text-muted-foreground">
                One per line, exactly as the connector&apos;s documentation gives its callback URL.
              </span>
            </label>
            {error ? (
              <p className="text-sm text-destructive" role="alert">
                {error}
              </p>
            ) : null}
            <div className="flex justify-end">
              <button
                type="submit"
                disabled={creating || !name.trim() || parseRedirectUris(redirectUris).length === 0}
                className={primaryButtonClass}
              >
                {creating ? (
                  <>
                    <Loader2 className="size-4 animate-spin" aria-hidden />
                    Creating…
                  </>
                ) : (
                  <>
                    Create client
                    <Plus className="size-3.5" aria-hidden />
                  </>
                )}
              </button>
            </div>
          </motion.form>
        )}
      </AnimatePresence>

      <div>
        <div className="flex items-baseline justify-between gap-3">
          <p className={stampClass}>Your clients</p>
          <p className="inline-flex items-center gap-1.5 font-mono text-[11px] tabular-nums text-muted-foreground">
            {refreshing ? <Loader2 className="size-3 animate-spin" aria-hidden /> : null}
            {clients.length} total
          </p>
        </div>

        {sorted.length === 0 ? (
          <p className="mt-4 border-y border-border py-6 text-sm text-muted-foreground">
            No clients yet.
          </p>
        ) : (
          <ul className="mt-4 divide-y divide-border border-y border-border">
            {sorted.map((client) => {
              const confirming = confirmId === client.id;
              return (
                <li
                  key={client.id}
                  className="flex flex-col gap-3 py-4 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-2">
                      <span className="size-1.5 shrink-0 rounded-full bg-primary" aria-hidden />
                      <span className="truncate text-sm font-medium text-foreground">{client.name}</span>
                      <span className="truncate font-mono text-[11px] text-muted-foreground">
                        {client.clientId}
                      </span>
                    </div>
                    <p className="mt-1 truncate pl-3.5 text-xs text-muted-foreground">
                      Created {formatDate(client.createdAt)}
                      {' · '}
                      {client.redirectUris.join(', ')}
                    </p>
                  </div>

                  <div className="flex shrink-0 items-center gap-1 pl-3.5 sm:pl-0">
                    {confirming ? (
                      <>
                        <button
                          type="button"
                          onClick={() => setConfirmId(null)}
                          disabled={deletingId === client.id}
                          className={ghostButtonClass}
                        >
                          Cancel
                        </button>
                        <button
                          type="button"
                          onClick={() => onDelete(client.id)}
                          disabled={deletingId === client.id}
                          className="inline-flex h-10 items-center gap-1.5 px-3 text-sm font-medium text-destructive disabled:opacity-40"
                        >
                          {deletingId === client.id ? (
                            <Loader2 className="size-3.5 animate-spin" aria-hidden />
                          ) : null}
                          Confirm delete
                        </button>
                      </>
                    ) : (
                      <button
                        type="button"
                        onClick={() => setConfirmId(client.id)}
                        className={cn(ghostButtonClass, 'hover:text-destructive')}
                      >
                        Delete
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
