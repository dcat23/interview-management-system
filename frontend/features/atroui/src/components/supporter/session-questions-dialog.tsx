'use client';

import { useEffect, useMemo, useRef, useState, useTransition, type Dispatch, type SetStateAction } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { BookOpenIcon, ClockIcon, Loader2Icon, PlusIcon, SearchIcon, XCircleIcon } from 'lucide-react';
import type { InterviewSession, ProposalMatch, Question, SessionQuestion } from '@feature/base/server';
import {
  getQuestionByIdAction,
  getQuestionsAction,
  getSessionProposalsAction,
  getSessionQuestionsAction,
  linkQuestionAction,
  reorderSessionQuestionsAction,
  unlinkQuestionAction,
} from '@feature/backend';
import { useClients } from '@feature/backend/hooks/client/use-clients';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogHeader,
  DialogTitle,
  DialogTrigger,
} from '../ui/common/dialog';
import { Tabs, TabsContent, TabsList, TabsTrigger } from '../ui/common/tabs';
import { Button } from '../ui/common/button';
import { Input } from '../ui/common/input';
import { Badge } from '../ui/common/badge';
import { SortableList, SortableListItem, type Item } from '../ui/common/sortable-list';
import { ProposeQuestionForm } from './propose-question-form';
import { BulkProposeForm } from './bulk-propose-form';

const SEARCH_DEBOUNCE_MS = 300;

type LinkedItem = Item & { sessionQuestion: SessionQuestion; question: Question };

interface Props {
  session: InterviewSession;
}

export function SessionQuestionsDialog({ session }: Props) {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [items, setItems] = useState<LinkedItem[]>([]);
  const itemsRef = useRef<LinkedItem[]>([]);
  // Question ids in the order the backend has them.
  const savedOrderRef = useRef<string[]>([]);
  const seededRef = useRef(false);
  const idMapRef = useRef(new Map<string, number>());
  const nextIdRef = useRef(1);

  const [isMutating, startMutation] = useTransition();

  const [query, setQuery] = useState('');
  const [debouncedQuery, setDebouncedQuery] = useState('');
  const searchTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  const { data: clientsPage } = useClients();
  const clientId = useMemo(
    () => clientsPage?.data.find((c) => c.name === session.clientName)?.id,
    [clientsPage, session.clientName],
  );

  function numericIdFor(questionId: string) {
    let id = idMapRef.current.get(questionId);
    if (id === undefined) {
      id = nextIdRef.current++;
      idMapRef.current.set(questionId, id);
    }
    return id;
  }

  function toItem(sessionQuestion: SessionQuestion, question: Question): LinkedItem {
    return {
      id: numericIdFor(question.id),
      text: question.body,
      checked: false,
      description: question.topic,
      sessionQuestion,
      question,
    };
  }

  const sessionQuestionsQuery = useQuery({
    queryKey: ['session-questions', session.id],
    queryFn: async () => {
      const response = await getSessionQuestionsAction(session.id);
      if (!response.success) {
        toast.error(response.message ?? 'Failed to load linked questions');
        return [];
      }
      const sorted = [...response.data].sort((a, b) => a.displayOrder - b.displayOrder);
      const questions = await Promise.all(sorted.map((sq) => getQuestionByIdAction(sq.questionId)));
      return sorted
        .map((sq, i) => ({ sessionQuestion: sq, question: questions[i]?.success ? questions[i].data : null }))
        .filter(
          (entry): entry is { sessionQuestion: SessionQuestion; question: Question } => entry.question !== null,
        );
    },
    enabled: open,
  });

  // Proposals still waiting for a reviewer, and rejections with their reasons. Approved ones are
  // linked questions by then.
  const proposalsQuery = useQuery({
    queryKey: ['session-proposals', session.id],
    queryFn: async () => {
      const response = await getSessionProposalsAction(session.id);
      if (!response.success) {
        toast.error(response.message ?? 'Failed to load questions waiting for review');
        return [];
      }
      return response.data.filter((proposal) => proposal.status !== 'APPROVED');
    },
    enabled: open,
  });

  useEffect(() => {
    // Wait out a refetch: the cached list may predate the last links, removals and reorders.
    if (open && sessionQuestionsQuery.data && !sessionQuestionsQuery.isFetching && !seededRef.current) {
      seededRef.current = true;
      savedOrderRef.current = sessionQuestionsQuery.data.map(({ sessionQuestion }) => sessionQuestion.questionId);
      setItems(sessionQuestionsQuery.data.map(({ sessionQuestion, question }) => toItem(sessionQuestion, question)));
    }
  }, [open, sessionQuestionsQuery.data, sessionQuestionsQuery.isFetching]);

  useEffect(() => {
    itemsRef.current = items;
  }, [items]);

  function handleOpenChange(next: boolean) {
    setOpen(next);
    if (!next) {
      seededRef.current = false;
      setItems([]);
      setQuery('');
      setDebouncedQuery('');
      void queryClient.invalidateQueries({ queryKey: ['session-questions', session.id], refetchType: 'none' });
    }
  }

  useEffect(() => {
    return () => {
      if (searchTimer.current) clearTimeout(searchTimer.current);
    };
  }, []);

  function handleQueryChange(value: string) {
    setQuery(value);
    if (searchTimer.current) clearTimeout(searchTimer.current);
    searchTimer.current = setTimeout(() => setDebouncedQuery(value.trim()), SEARCH_DEBOUNCE_MS);
  }

  const searchQuery = useQuery({
    queryKey: ['session-question-search', clientId, debouncedQuery],
    queryFn: async () => {
      const response = await getQuestionsAction({ clientId, q: debouncedQuery || undefined, limit: 20 });
      if (!response.success) {
        toast.error(response.message ?? 'Failed to search questions');
      }
      return response.data.data;
    },
    enabled: open,
  });

  const linkedQuestionIds = useMemo(() => new Set(items.map((item) => item.sessionQuestion.questionId)), [items]);

  function handleCompleteItem(id: number) {
    setItems((prev) => prev.map((item) => (item.id === id ? { ...item, checked: !item.checked } : item)));
  }

  function handleUnlink(item: LinkedItem) {
    startMutation(async () => {
      const response = await unlinkQuestionAction({ sessionId: session.id, questionId: item.sessionQuestion.questionId });
      if (!response.success) {
        toast.error(response.message ?? 'Failed to remove question');
        setItems((prev) => inSavedOrder([...prev, item]));
      }
    });
  }

  function inSavedOrder(list: LinkedItem[]) {
    const position = (item: LinkedItem) => {
      const index = savedOrderRef.current.indexOf(item.sessionQuestion.questionId);
      return index === -1 ? savedOrderRef.current.length : index;
    };
    return [...list].sort((a, b) => position(a) - position(b));
  }

  function handleDragEnd() {
    const questionIds = itemsRef.current.map((item) => item.sessionQuestion.questionId);
    const saved = savedOrderRef.current.filter((id) => questionIds.includes(id));
    if (questionIds.join() === saved.join()) return;
    startMutation(async () => {
      const response = await reorderSessionQuestionsAction(session.id, { questionIds });
      if (response.success) {
        savedOrderRef.current = questionIds;
      } else {
        toast.error(response.message ?? 'Failed to save the new order');
        setItems(inSavedOrder);
      }
    });
  }

  // SortableList's internal trash-button handler filters its `items` state directly via
  // `setItems` (see sortable-list.tsx) — intercepting the setter here is the only hook point
  // to notice a removal and fire the matching unlink call against the backend.
  const handleItemsChange: Dispatch<SetStateAction<Item[]>> = (action) => {
    setItems((prev) => {
      const next = (typeof action === 'function' ? (action as (p: Item[]) => Item[])(prev) : action) as LinkedItem[];
      const nextIds = new Set(next.map((item) => item.id));
      for (const item of prev) {
        if (!nextIds.has(item.id)) handleUnlink(item);
      }
      return next;
    });
  };

  async function linkQuestion(question: Question) {
    const response = await linkQuestionAction(session.id, { questionId: question.id, displayOrder: items.length + 1 });
    if (response.success && response.data) {
      savedOrderRef.current = [...savedOrderRef.current, question.id];
      setItems((prev) => [...prev, toItem(response.data, question)]);
      toast.success('Question linked to session');
    } else {
      toast.error(response.message ?? 'Failed to link question');
    }
  }

  function handleLink(question: Question) {
    if (isMutating || linkedQuestionIds.has(question.id)) return;
    startMutation(() => linkQuestion(question));
  }

  function handleLinkMatch(match: ProposalMatch) {
    if (isMutating || linkedQuestionIds.has(match.id)) return;
    startMutation(async () => {
      const response = await getQuestionByIdAction(match.id);
      if (response.success) {
        await linkQuestion(response.data);
      } else {
        toast.error(response.message ?? 'Failed to load the question');
      }
    });
  }

  // A bulk upload may link questions as well as propose them: reload both lists.
  function handleBulkApplied() {
    seededRef.current = false;
    void sessionQuestionsQuery.refetch();
    void proposalsQuery.refetch();
  }

  function renderItem(
    item: Item,
    order: number,
    onCompleteItem: (id: number) => void,
    onRemoveItem: (id: number) => void,
  ) {
    return (
      <SortableListItem
        key={item.id}
        item={item}
        order={order}
        onCompleteItem={onCompleteItem}
        onRemoveItem={onRemoveItem}
        handleDrag={() => undefined}
        onDragEnd={handleDragEnd}
        className="my-2"
      />
    );
  }

  const results = searchQuery.data ?? [];

  return (
    <Dialog open={open} onOpenChange={handleOpenChange}>
      <DialogTrigger asChild>
        <Button variant="outline" size="sm" className="flex-1">
          <BookOpenIcon />
          Questions
        </Button>
      </DialogTrigger>
      <DialogContent className="flex max-h-[85vh] flex-col sm:max-w-2xl">
        <DialogHeader>
          <DialogTitle>Interview questions</DialogTitle>
          <DialogDescription>
            {session.candidateName ?? 'This session'} &middot; {session.round}
          </DialogDescription>
        </DialogHeader>

        <div className="min-h-0 flex-1 overflow-y-auto">
          <div className="flex items-center gap-2 pb-2">
            <span className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
              Linked questions
            </span>
            <span className="font-mono text-xs text-muted-foreground">{items.length}</span>
          </div>

          {sessionQuestionsQuery.isLoading || (sessionQuestionsQuery.isFetching && items.length === 0) ? (
            <div className="flex items-center justify-center py-8">
              <Loader2Icon className="h-4 w-4 animate-spin text-muted-foreground" />
            </div>
          ) : items.length > 0 ? (
            <SortableList
              items={items}
              setItems={handleItemsChange}
              onCompleteItem={handleCompleteItem}
              renderItem={renderItem}
            />
          ) : (
            <p className="rounded-lg border border-dashed border-border py-6 text-center text-sm text-muted-foreground">
              No questions linked yet. Add some below.
            </p>
          )}

          {(proposalsQuery.data?.length ?? 0) > 0 ? (
            <div className="mt-4 flex flex-col gap-2">
              <div className="flex items-center gap-2">
                <span className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
                  Sent for review
                </span>
                <span className="font-mono text-xs text-muted-foreground">{proposalsQuery.data?.length}</span>
              </div>
              {proposalsQuery.data?.map((proposal) => (
                <div key={proposal.id} className="flex items-start gap-2 rounded-lg border border-dashed border-border p-3">
                  {proposal.status === 'REJECTED' ? (
                    <XCircleIcon className="mt-0.5 h-4 w-4 shrink-0 text-destructive" />
                  ) : (
                    <ClockIcon className="mt-0.5 h-4 w-4 shrink-0 text-muted-foreground" />
                  )}
                  <div className="min-w-0 flex-1 space-y-1">
                    <p className="text-sm leading-relaxed">{proposal.body}</p>
                    <p className="text-xs text-muted-foreground">
                      {proposal.status === 'REJECTED'
                        ? `Rejected${proposal.rejectionReason ? `: ${proposal.rejectionReason}` : ''}`
                        : 'Waiting for a reviewer'}
                    </p>
                  </div>
                </div>
              ))}
            </div>
          ) : null}

          <Tabs defaultValue="create" className="mt-4">
            <TabsList className="w-full">
              <TabsTrigger value="create" className="flex-1">
                Add question
              </TabsTrigger>
              <TabsTrigger value="bulk" className="flex-1">
                Bulk upload
              </TabsTrigger>
              <TabsTrigger value="search" className="flex-1">
                Search bank
              </TabsTrigger>
            </TabsList>

            <TabsContent value="create" className="pt-3">
              <ProposeQuestionForm
                session={session}
                linkedQuestionIds={linkedQuestionIds}
                nextDisplayOrder={items.length + 1}
                busy={isMutating}
                onLinkMatch={handleLinkMatch}
                onProposed={() => proposalsQuery.refetch()}
              />
            </TabsContent>

            <TabsContent value="bulk" className="pt-3">
              <BulkProposeForm
                session={session}
                linkedQuestionIds={linkedQuestionIds}
                nextDisplayOrder={items.length + 1}
                busy={isMutating}
                onApplied={handleBulkApplied}
              />
            </TabsContent>

            <TabsContent value="search" className="flex flex-col gap-3 pt-3">
              <div className="relative">
                <SearchIcon className="absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-muted-foreground" />
                <Input
                  value={query}
                  onChange={(e) => handleQueryChange(e.target.value)}
                  placeholder="Search questions or topics..."
                  className="pl-9"
                />
              </div>
              <div className="flex flex-col gap-2">
                {searchQuery.isLoading ? (
                  <div className="flex items-center justify-center py-6">
                    <Loader2Icon className="h-4 w-4 animate-spin text-muted-foreground" />
                  </div>
                ) : results.length > 0 ? (
                  results.map((question) => {
                    const linked = linkedQuestionIds.has(question.id);
                    return (
                      <div
                        key={question.id}
                        className="flex items-start gap-3 rounded-lg border border-border bg-background p-3"
                      >
                        <div className="min-w-0 flex-1 space-y-1.5">
                          <Badge variant="outline" className="text-[10px]">
                            {question.topic}
                          </Badge>
                          <p className="line-clamp-2 text-sm leading-relaxed">{question.body}</p>
                        </div>
                        <Button
                          type="button"
                          variant={linked ? 'secondary' : 'outline'}
                          size="sm"
                          className="shrink-0"
                          disabled={linked || isMutating}
                          onClick={() => handleLink(question)}
                        >
                          {linked ? 'Linked' : (
                            <>
                              <PlusIcon />
                              Link
                            </>
                          )}
                        </Button>
                      </div>
                    );
                  })
                ) : (
                  <p className="py-6 text-center text-sm text-muted-foreground">No questions match your search.</p>
                )}
              </div>
            </TabsContent>
          </Tabs>
        </div>
      </DialogContent>
    </Dialog>
  );
}

export default SessionQuestionsDialog;
