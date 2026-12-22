'use client';

import { useState, useTransition } from 'react';
import { keepPreviousData, useQuery, useQueryClient } from '@tanstack/react-query';
import { toast } from 'sonner';
import { AlertTriangle, Check, ChevronLeft, ChevronRight, Loader2, X } from 'lucide-react';

import { approveProposalAction, getProposalsAction, rejectProposalAction } from '@feature/backend';
import type { ProposalStatus, QuestionProposal } from '@feature/base/server';
import { cn } from '../../lib/ui/utils';
import { Badge } from '../ui/common/badge';
import { Button } from '../ui/common/button';
import { Input } from '../ui/common/input';
import { Skeleton } from '../ui/common/skeleton';
import { Textarea } from '../ui/common/textarea';
import {
  Dialog,
  DialogContent,
  DialogDescription,
  DialogFooter,
  DialogHeader,
  DialogTitle,
} from '../ui/common/dialog';
import { formatDate } from '../supporter/settings-fields';

const PAGE_LIMIT = 20;

const STATUS_LABEL: Record<ProposalStatus, string> = {
  PENDING: 'Waiting',
  APPROVED: 'Approved',
  REJECTED: 'Rejected',
};

function unique(values: string[]): string[] {
  return values.filter((value, index) => values.indexOf(value) === index);
}

type Review = { kind: 'approve' | 'reject'; proposal: QuestionProposal };

/**
 * The reviewer's list of question proposals. Approving posts the question to the bank as the
 * reviewer and links it to the proposal's session; the text and topics can be edited first.
 */
export function ProposalReviewList() {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<ProposalStatus>('PENDING');
  const [page, setPage] = useState(0);
  const [review, setReview] = useState<Review | null>(null);

  const { data, isLoading, isFetching, isPlaceholderData } = useQuery({
    queryKey: ['question-proposals', status, page],
    queryFn: async () => {
      const response = await getProposalsAction({
        status,
        page,
        limit: PAGE_LIMIT,
        // Oldest first while waiting, so nothing sits forever; newest first once reviewed.
        sort: status === 'PENDING' ? 'createdAt,asc' : 'reviewedAt,desc',
      });
      if (!response.success) {
        toast.error(response.message ?? 'Failed to load proposals');
      }
      return response.data;
    },
    placeholderData: keepPreviousData,
  });

  const proposals = data?.data ?? [];
  const total = data?.total ?? 0;
  const pageCount = Math.max(1, Math.ceil(total / PAGE_LIMIT));

  function changeStatus(next: ProposalStatus) {
    setStatus(next);
    setPage(0);
  }

  function onReviewed() {
    setReview(null);
    queryClient.invalidateQueries({ queryKey: ['question-proposals'] });
  }

  return (
    <section className="flex flex-col gap-6">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight">Question proposals</h1>
        <p className="mt-1 text-muted-foreground">
          New questions wait here before they reach the question bank. Check them for client details and duplicates.
        </p>
      </div>

      <div className="flex flex-wrap items-center gap-2">
        {(Object.keys(STATUS_LABEL) as ProposalStatus[]).map((value) => (
          <button
            key={value}
            type="button"
            onClick={() => changeStatus(value)}
            aria-pressed={status === value}
            className={cn(
              'h-8 rounded-lg border px-3 text-xs font-medium transition-colors',
              status === value
                ? 'border-primary bg-primary/10 text-foreground'
                : 'border-border text-muted-foreground hover:border-foreground/40 hover:text-foreground',
            )}
          >
            {STATUS_LABEL[value]}
          </button>
        ))}
        {isFetching && !isLoading ? <Loader2 className="h-4 w-4 animate-spin text-muted-foreground" /> : null}
      </div>

      {isLoading ? (
        <div className="flex flex-col gap-3">
          {Array.from({ length: 3 }).map((_, i) => (
            <Skeleton key={i} className="h-32 w-full rounded-xl" />
          ))}
        </div>
      ) : proposals.length === 0 ? (
        <p className="rounded-xl border border-dashed border-border py-12 text-center text-sm text-muted-foreground">
          {status === 'PENDING' ? 'Nothing waiting for review.' : `No ${STATUS_LABEL[status].toLowerCase()} proposals.`}
        </p>
      ) : (
        <ul className={cn('flex flex-col gap-3', isPlaceholderData && 'opacity-60')}>
          {proposals.map((proposal) => (
            <li key={proposal.id}>
              <ProposalCard
                proposal={proposal}
                onApprove={() => setReview({ kind: 'approve', proposal })}
                onReject={() => setReview({ kind: 'reject', proposal })}
              />
            </li>
          ))}
        </ul>
      )}

      {pageCount > 1 ? (
        <div className="flex items-center justify-end gap-2 text-sm text-muted-foreground">
          <span>
            Page {page + 1} of {pageCount}
          </span>
          <Button variant="outline" size="icon" disabled={page === 0} onClick={() => setPage((p) => p - 1)} aria-label="Previous page">
            <ChevronLeft />
          </Button>
          <Button
            variant="outline"
            size="icon"
            disabled={page + 1 >= pageCount}
            onClick={() => setPage((p) => p + 1)}
            aria-label="Next page"
          >
            <ChevronRight />
          </Button>
        </div>
      ) : null}

      <ReviewDialog review={review} onClose={() => setReview(null)} onReviewed={onReviewed} />
    </section>
  );
}

interface CardProps {
  proposal: QuestionProposal;
  onApprove: () => void;
  onReject: () => void;
}

function ProposalCard({ proposal, onApprove, onReject }: CardProps) {
  const sameText = proposal.matches.some((match) => match.sameText);
  return (
    <article className="flex flex-col gap-3 rounded-xl border border-border bg-card p-4">
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1 text-xs text-muted-foreground">
        <span className="font-medium text-foreground">{proposal.clientName ?? 'Unknown client'}</span>
        {proposal.round ? <span>&middot; {proposal.round}</span> : null}
        <span>&middot; proposed by {proposal.proposedBy.name ?? 'unknown'}</span>
        <span>&middot; {formatDate(proposal.createdAt)}</span>
        {proposal.status !== 'PENDING' ? (
          <Badge variant={proposal.status === 'APPROVED' ? 'secondary' : 'outline'} className="ml-auto text-[10px]">
            {STATUS_LABEL[proposal.status]}
            {proposal.reviewedBy?.name ? ` by ${proposal.reviewedBy.name}` : ''}
          </Badge>
        ) : null}
      </div>

      <p className="text-sm leading-relaxed">{proposal.body}</p>
      <div className="flex flex-wrap gap-1.5">
        {proposal.tags.map((tag) => (
          <Badge key={tag} variant="outline" className="text-[10px]">
            {tag}
          </Badge>
        ))}
      </div>
      {proposal.notes ? <p className="text-xs text-muted-foreground">Session notes: {proposal.notes}</p> : null}

      {proposal.clientNameWarnings.length > 0 ? (
        <div className="flex gap-2 rounded-lg border border-amber-500/40 bg-amber-500/10 p-3 text-sm">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
          <p>
            Mentions {unique(proposal.clientNameWarnings.map((hit) => hit.clientName)).join(', ')}, also a client
            name. Approve only if it means the technology or word, not the client.
          </p>
        </div>
      ) : null}

      {proposal.matches.length > 0 ? (
        <details className="rounded-lg border border-border p-3 text-sm" open={sameText}>
          <summary className="cursor-pointer text-xs font-medium text-muted-foreground">
            {proposal.matches.length} close question{proposal.matches.length === 1 ? '' : 's'} in the bank
            {sameText ? ' (one has the same text)' : ''}
          </summary>
          <ul className="mt-2 flex flex-col gap-2">
            {proposal.matches.map((match) => (
              <li key={match.id} className="flex items-start gap-2">
                {match.sameText ? <Badge className="shrink-0 text-[10px]">Same text</Badge> : null}
                <span className={cn(match.body === null && 'text-muted-foreground')}>{match.body ?? 'Unavailable'}</span>
              </li>
            ))}
          </ul>
        </details>
      ) : null}

      {proposal.status === 'REJECTED' && proposal.rejectionReason ? (
        <p className="text-xs text-muted-foreground">Reason: {proposal.rejectionReason}</p>
      ) : null}

      {proposal.status === 'PENDING' ? (
        <div className="flex justify-end gap-2">
          <Button variant="outline" size="sm" onClick={onReject}>
            <X aria-hidden />
            Reject
          </Button>
          <Button size="sm" onClick={onApprove}>
            <Check aria-hidden />
            Approve
          </Button>
        </div>
      ) : null}
    </article>
  );
}

interface ReviewDialogProps {
  review: Review | null;
  onClose: () => void;
  onReviewed: () => void;
}

function ReviewDialog({ review, onClose, onReviewed }: ReviewDialogProps) {
  return (
    <Dialog open={review !== null} onOpenChange={(open) => !open && onClose()}>
      <DialogContent className="sm:max-w-lg">
        {review ? (
          // Keyed so each opening starts from the proposal's own text.
          <ReviewForm key={`${review.kind}-${review.proposal.id}`} review={review} onClose={onClose} onReviewed={onReviewed} />
        ) : null}
      </DialogContent>
    </Dialog>
  );
}

function ReviewForm({ review, onClose, onReviewed }: { review: Review; onClose: () => void; onReviewed: () => void }) {
  const { kind, proposal } = review;
  const [body, setBody] = useState(proposal.body);
  const [tags, setTags] = useState(proposal.tags.join(', '));
  const [reason, setReason] = useState('');
  const [isPending, startTransition] = useTransition();

  function submit() {
    startTransition(async () => {
      if (kind === 'reject') {
        const response = await rejectProposalAction({ id: proposal.id, reason: reason.trim() });
        if (response.success) {
          toast.success('Proposal rejected');
          onReviewed();
        } else {
          toast.error(response.message ?? 'Failed to reject the proposal');
        }
        return;
      }
      const nextTags = tags.split(',').map((tag) => tag.trim()).filter(Boolean);
      const bodyChanged = body.trim() !== proposal.body;
      const tagsChanged = nextTags.join(',') !== proposal.tags.join(',');
      const response = await approveProposalAction({
        id: proposal.id,
        body: bodyChanged ? body.trim() : undefined,
        tags: tagsChanged ? nextTags : undefined,
      });
      if (response.success) {
        toast.success('Approved: added to the question bank and linked to the session');
        onReviewed();
      } else {
        toast.error(response.message ?? 'Failed to approve the proposal');
      }
    });
  }

  return (
    <>
      <DialogHeader>
        <DialogTitle>{kind === 'approve' ? 'Approve question' : 'Reject question'}</DialogTitle>
        <DialogDescription>
          {kind === 'approve'
            ? 'It is added to the question bank under your name and linked to the session. Edit it first if needed.'
            : 'Nothing is added. The proposer sees your reason.'}
        </DialogDescription>
      </DialogHeader>

      {kind === 'approve' ? (
        <div className="flex flex-col gap-3">
          <div className="space-y-1.5">
            <label className="text-xs font-medium text-muted-foreground" htmlFor="review-body">
              Question
            </label>
            <Textarea id="review-body" value={body} onChange={(e) => setBody(e.target.value)} rows={4} />
          </div>
          <div className="space-y-1.5">
            <label className="text-xs font-medium text-muted-foreground" htmlFor="review-tags">
              Topics
            </label>
            <Input id="review-tags" value={tags} onChange={(e) => setTags(e.target.value)} />
          </div>
        </div>
      ) : (
        <div className="space-y-1.5">
          <label className="text-xs font-medium text-muted-foreground" htmlFor="review-reason">
            Reason
          </label>
          <Textarea
            id="review-reason"
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="e.g. Duplicate of an existing question"
            rows={3}
          />
        </div>
      )}

      <DialogFooter>
        <Button variant="outline" onClick={onClose} disabled={isPending}>
          Cancel
        </Button>
        <Button
          onClick={submit}
          disabled={isPending || (kind === 'approve' ? !body.trim() : !reason.trim())}
          variant={kind === 'reject' ? 'destructive' : 'default'}
        >
          {isPending ? <Loader2 className="animate-spin" /> : null}
          {kind === 'approve' ? 'Approve' : 'Reject'}
        </Button>
      </DialogFooter>
    </>
  );
}

export default ProposalReviewList;
