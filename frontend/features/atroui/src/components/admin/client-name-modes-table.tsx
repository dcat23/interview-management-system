'use client';

import { useState } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { ChevronLeft, ChevronRight, Loader2, Search } from 'lucide-react';

import { getClientsAction, updateClientAction } from '@feature/backend';
import { useDebouncedValue } from '@feature/base';
import type { Client, NameMatchMode } from '@feature/base/server';
import { cn } from '../../lib/ui/utils';
import { Input } from '../ui/common/input';
import { Skeleton } from '../ui/common/skeleton';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '../ui/common/table';

const PAGE_LIMIT = 20;

const MODE_HELP: Record<NameMatchMode, string> = {
  BLOCK: 'A question naming this client is refused until the detail moves into the notes.',
  WARN: 'Allowed, and shown to the reviewer. For names that are also common words or technologies.',
};

/**
 * The client-name check's mode per client. Admins only: the backend refuses anyone else.
 */
export function ClientNameModesTable() {
  const queryClient = useQueryClient();
  const [search, setSearch] = useState('');
  const debouncedSearch = useDebouncedValue(search.trim(), 300);
  const [page, setPage] = useState(0);
  const [saving, setSaving] = useState<string | null>(null);

  const { data, isLoading, isFetching } = useQuery({
    queryKey: ['admin-clients', debouncedSearch, page],
    queryFn: async () => {
      const response = await getClientsAction({
        search: debouncedSearch || undefined,
        page,
        limit: PAGE_LIMIT,
        sort: 'name,asc',
      });
      if (!response.success) {
        toast.error(response.message ?? 'Failed to load clients');
      }
      return response.data;
    },
    placeholderData: keepPreviousData,
  });

  const clients = data?.data ?? [];
  const pageCount = Math.max(1, Math.ceil((data?.total ?? 0) / PAGE_LIMIT));

  async function setMode(client: Client, mode: NameMatchMode) {
    if (client.nameMatchMode === mode) return;
    setSaving(client.id);
    const response = await updateClientAction({ id: client.id, nameMatchMode: mode });
    setSaving(null);
    if (response.success) {
      toast.success(`${client.name}: ${mode === 'WARN' ? 'warn only' : 'blocked'}`);
      queryClient.invalidateQueries({ queryKey: ['admin-clients'] });
    } else {
      toast.error(response.message ?? 'Failed to update the client');
    }
  }

  return (
    <section className="flex flex-col gap-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Clients</h1>
        <p className="mt-1 max-w-2xl text-muted-foreground">
          New questions are checked for client names. {MODE_HELP.BLOCK} Set a client to warn when its name is also a
          common word or technology, such as Oracle or Target.
        </p>
      </div>

      <div className="relative max-w-sm">
        <Search className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
        <Input
          value={search}
          onChange={(e) => {
            setSearch(e.target.value);
            setPage(0);
          }}
          placeholder="Search clients..."
          className="pl-9"
        />
      </div>

      <div className="rounded-xl border border-border">
        <Table>
          <TableHeader>
            <TableRow>
              <TableHead>Client</TableHead>
              <TableHead>Industry</TableHead>
              <TableHead className="w-56">Name in a question</TableHead>
            </TableRow>
          </TableHeader>
          <TableBody>
            {isLoading
              ? Array.from({ length: 5 }).map((_, i) => (
                  <TableRow key={i}>
                    <TableCell colSpan={3}>
                      <Skeleton className="h-6 w-full" />
                    </TableCell>
                  </TableRow>
                ))
              : clients.map((client) => (
                  <TableRow key={client.id}>
                    <TableCell className="font-medium">{client.name}</TableCell>
                    <TableCell className="text-muted-foreground">{client.industry ?? '—'}</TableCell>
                    <TableCell>
                      <div className="flex items-center gap-1" role="radiogroup" aria-label={`${client.name} name check`}>
                        {(['BLOCK', 'WARN'] as const).map((mode) => (
                          <button
                            key={mode}
                            type="button"
                            role="radio"
                            aria-checked={client.nameMatchMode === mode}
                            title={MODE_HELP[mode]}
                            disabled={saving === client.id}
                            onClick={() => setMode(client, mode)}
                            className={cn(
                              'h-7 rounded-md border px-2.5 text-xs font-medium transition-colors disabled:opacity-50',
                              client.nameMatchMode === mode
                                ? mode === 'BLOCK'
                                  ? 'border-destructive/50 bg-destructive/10 text-foreground'
                                  : 'border-amber-500/50 bg-amber-500/10 text-foreground'
                                : 'border-border text-muted-foreground hover:text-foreground',
                            )}
                          >
                            {mode === 'BLOCK' ? 'Block' : 'Warn'}
                          </button>
                        ))}
                        {saving === client.id ? <Loader2 className="h-3.5 w-3.5 animate-spin text-muted-foreground" /> : null}
                      </div>
                    </TableCell>
                  </TableRow>
                ))}
            {!isLoading && clients.length === 0 ? (
              <TableRow>
                <TableCell colSpan={3} className="py-8 text-center text-sm text-muted-foreground">
                  No clients found.
                </TableCell>
              </TableRow>
            ) : null}
          </TableBody>
        </Table>
      </div>

      {pageCount > 1 ? (
        <div className="flex items-center justify-end gap-2 text-sm text-muted-foreground">
          {isFetching ? <Loader2 className="h-4 w-4 animate-spin" /> : null}
          <span>
            Page {page + 1} of {pageCount}
          </span>
          <button
            type="button"
            className="rounded-md border border-border p-1.5 disabled:opacity-50"
            disabled={page === 0}
            onClick={() => setPage((p) => p - 1)}
            aria-label="Previous page"
          >
            <ChevronLeft className="h-4 w-4" />
          </button>
          <button
            type="button"
            className="rounded-md border border-border p-1.5 disabled:opacity-50"
            disabled={page + 1 >= pageCount}
            onClick={() => setPage((p) => p + 1)}
            aria-label="Next page"
          >
            <ChevronRight className="h-4 w-4" />
          </button>
        </div>
      ) : null}
    </section>
  );
}

export default ClientNameModesTable;
