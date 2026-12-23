'use client';

import { useState, useTransition } from 'react';
import { toast } from 'sonner';
import { AlertTriangleIcon, BanIcon, Loader2Icon, PlusIcon, SearchCheckIcon, SendIcon } from 'lucide-react';
import type { InterviewSession, ProposalCheck, ProposalMatch } from '@feature/base/server';
import { checkProposalAction, createProposalAction } from '@feature/backend';
import { Button } from '../ui/common/button';
import { Input } from '../ui/common/input';
import { Textarea } from '../ui/common/textarea';
import { Badge } from '../ui/common/badge';

interface Props {
  session: InterviewSession;
  linkedQuestionIds: Set<string>;
  nextDisplayOrder: number;
  busy: boolean;
  onLinkMatch: (match: ProposalMatch) => void;
  onProposed: () => void;
}

function splitTags(value: string): string[] {
  return value
    .split(',')
    .map((tag) => tag.trim())
    .filter(Boolean);
}

/**
 * Adding a question to a session: the draft is first compared with existing questions, so a close
 * one can be linked instead, and checked for client names. Otherwise it is sent for review; a
 * reviewer approves it into the question bank and it is linked to the session then.
 */
export function ProposeQuestionForm({ session, linkedQuestionIds, nextDisplayOrder, busy, onLinkMatch, onProposed }: Props) {
  const [body, setBody] = useState('');
  const [tags, setTags] = useState(session.technology ?? '');
  const [notes, setNotes] = useState('');
  const [check, setCheck] = useState<ProposalCheck | null>(null);
  const [checkedFor, setCheckedFor] = useState('');
  const [isPending, startTransition] = useTransition();

  const draftKey = `${body.trim()}\u0000${tags}`;
  const stale = check === null || checkedFor !== draftKey;
  const working = busy || isPending;

  function handleCheck() {
    const bodyValue = body.trim();
    if (!bodyValue) {
      toast.error('Question text is required.');
      return;
    }
    startTransition(async () => {
      const response = await checkProposalAction({ sessionId: session.id, body: bodyValue, tags: splitTags(tags) });
      if (response.success && response.data) {
        setCheck(response.data);
        setCheckedFor(draftKey);
      } else {
        toast.error(response.message ?? 'Failed to check the question');
      }
    });
  }

  function handleSubmit() {
    startTransition(async () => {
      const response = await createProposalAction({
        sessionId: session.id,
        body: body.trim(),
        tags: splitTags(tags),
        notes: notes.trim() || undefined,
        displayOrder: nextDisplayOrder,
      });
      if (response.success && response.data) {
        toast.success('Sent for review. It joins the session once a reviewer approves it.');
        setBody('');
        setNotes('');
        setCheck(null);
        setCheckedFor('');
        onProposed();
      } else {
        toast.error(response.message ?? 'Failed to send the question for review');
      }
    });
  }

  const blocking = check?.clientNameHits.filter((hit) => hit.mode === 'BLOCK') ?? [];
  const warnings = check?.clientNameHits.filter((hit) => hit.mode === 'WARN') ?? [];
  const sameText = check?.matches.find((match) => match.sameText);

  return (
    <div className="flex flex-col gap-3">
      <div className="space-y-1.5">
        <label className="text-xs font-medium text-muted-foreground" htmlFor="new-question-body">
          Question
        </label>
        <Textarea
          id="new-question-body"
          value={body}
          onChange={(e) => setBody(e.target.value)}
          placeholder="What would you like to ask?"
          rows={3}
        />
      </div>
      <div className="space-y-1.5">
        <label className="text-xs font-medium text-muted-foreground" htmlFor="new-question-tags">
          Topics
        </label>
        <Input
          id="new-question-tags"
          value={tags}
          onChange={(e) => setTags(e.target.value)}
          placeholder="Comma-separated, e.g. spring, ioc"
        />
      </div>
      <div className="space-y-1.5">
        <label className="text-xs font-medium text-muted-foreground" htmlFor="new-question-notes">
          Description
        </label>
        <Textarea
          id="new-question-notes"
          value={notes}
          onChange={(e) => setNotes(e.target.value)}
          placeholder="Notes for this session (optional). Client details go here, not in the question."
          rows={2}
        />
      </div>

      {check && !stale ? (
        <div className="flex flex-col gap-2">
          {blocking.length > 0 ? (
            <div className="flex gap-2 rounded-lg border border-destructive/40 bg-destructive/10 p-3 text-sm">
              <BanIcon className="mt-0.5 h-4 w-4 shrink-0 text-destructive" />
              <p>
                The question names {blocking.map((hit) => hit.clientName).filter((v, i, a) => a.indexOf(v) === i).join(', ')}.
                Move client details into the description.
              </p>
            </div>
          ) : null}
          {warnings.length > 0 ? (
            <div className="flex gap-2 rounded-lg border border-amber-500/40 bg-amber-500/10 p-3 text-sm">
              <AlertTriangleIcon className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
              <p>
                Mentions {warnings.map((hit) => hit.clientName).filter((v, i, a) => a.indexOf(v) === i).join(', ')}, which
                is also a client name. The reviewer will see this.
              </p>
            </div>
          ) : null}

          <span className="text-xs font-medium uppercase tracking-wide text-muted-foreground">
            {check.matches.length > 0 ? 'Close questions already in the bank' : 'No close questions in the bank'}
          </span>
          {check.matches.map((match) => {
            const linked = linkedQuestionIds.has(match.id);
            return (
              <div key={match.id} className="flex items-start gap-3 rounded-lg border border-border bg-background p-3">
                <div className="min-w-0 flex-1 space-y-1.5">
                  <div className="flex flex-wrap gap-1.5">
                    {match.topic ? (
                      <Badge variant="outline" className="text-[10px]">
                        {match.topic}
                      </Badge>
                    ) : null}
                    {match.sameText ? <Badge className="text-[10px]">Same text</Badge> : null}
                  </div>
                  <p className="line-clamp-3 text-sm leading-relaxed">{match.body ?? 'Unavailable'}</p>
                </div>
                <Button
                  type="button"
                  variant={linked ? 'secondary' : 'outline'}
                  size="sm"
                  className="shrink-0"
                  disabled={linked || working || match.body === null}
                  onClick={() => onLinkMatch(match)}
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
          })}
        </div>
      ) : null}

      <div className="flex justify-end gap-2">
        <Button type="button" size="sm" variant={stale ? 'default' : 'outline'} disabled={working || !body.trim()} onClick={handleCheck}>
          {isPending && stale ? <Loader2Icon className="animate-spin" /> : <SearchCheckIcon />}
          Check
        </Button>
        <Button
          type="button"
          size="sm"
          disabled={working || stale || blocking.length > 0 || Boolean(sameText)}
          title={sameText ? 'The same question is already in the bank: link it instead.' : undefined}
          onClick={handleSubmit}
        >
          {isPending && !stale ? <Loader2Icon className="animate-spin" /> : <SendIcon />}
          Send for review
        </Button>
      </div>
    </div>
  );
}

export default ProposeQuestionForm;
