'use client';

import { useMemo, useRef, useState, useTransition, type ChangeEvent } from 'react';
import { toast } from 'sonner';
import { FileUpIcon, Loader2Icon, SearchCheckIcon, SendIcon, XIcon } from 'lucide-react';
import type {
  BulkApplySummary,
  BulkCheck,
  BulkCheckAction,
  BulkCheckRow,
  BulkProposalRow,
  InterviewSession,
} from '@feature/base/server';
import { applyBulkProposalsAction, BULK_MAX_ROWS, checkBulkProposalsAction } from '@feature/backend';
import { Button } from '../ui/common/button';
import { Textarea } from '../ui/common/textarea';
import { Badge } from '../ui/common/badge';
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from '../ui/common/select';
import { parseBulkUpload } from './bulk-upload-rows';

interface Props {
  session: InterviewSession;
  linkedQuestionIds: Set<string>;
  nextDisplayOrder: number;
  busy: boolean;
  /** Something was proposed or linked: refresh the session's lists. */
  onApplied: () => void;
}

const PROPOSE = 'PROPOSE';
const SKIP = 'SKIP';
const LINK_PREFIX = 'LINK:';

/** 'PROPOSE', 'SKIP' or 'LINK:<question id>'. */
type Choice = string;

const ACTION_LABEL: Record<BulkCheckAction, string> = {
  PROPOSE: 'New',
  LINK: 'Same text in the bank',
  ALREADY_LINKED: 'Already in this session',
  ALREADY_PENDING: 'Already waiting for review',
  DUPLICATE: 'Repeated',
  BLOCKED: 'Names a client',
  INVALID: 'No question',
};

function defaultChoice(row: BulkCheckRow): Choice {
  if (row.action === 'PROPOSE') return PROPOSE;
  if (row.action === 'LINK' && row.questionId) return LINK_PREFIX + row.questionId;
  return SKIP;
}

/** Rows whose action the uploader can change; the others are skipped. */
function choosable(row: BulkCheckRow) {
  return row.action === 'PROPOSE' || row.action === 'LINK' || (row.action === 'BLOCKED' && row.matches.length > 0);
}

function truncate(text: string, length: number) {
  return text.length > length ? `${text.slice(0, length - 1)}…` : text;
}

function distinctNames(row: BulkCheckRow, mode: 'BLOCK' | 'WARN') {
  return [...new Set(row.clientNameHits.filter((hit) => hit.mode === mode).map((hit) => hit.clientName))].join(', ');
}

/**
 * Bulk upload: questions pasted (one per line, tab-separated topics and notes, as copied from a
 * spreadsheet) or read from a CSV file. The check returns a review list with each row's close
 * questions, client-name hits and a proposed action, and saves nothing. The uploader then
 * confirms or changes each row's action: send it for review, link a close question, or skip it.
 */
export function BulkProposeForm({ session, linkedQuestionIds, nextDisplayOrder, busy, onApplied }: Props) {
  const [text, setText] = useState('');
  const [file, setFile] = useState<{ name: string; rows: BulkProposalRow[] } | null>(null);
  const [review, setReview] = useState<BulkCheck | null>(null);
  const [reviewedRows, setReviewedRows] = useState<BulkProposalRow[] | null>(null);
  const [choices, setChoices] = useState<Record<number, Choice>>({});
  const [result, setResult] = useState<BulkApplySummary | null>(null);
  const [isPending, startTransition] = useTransition();
  const fileInput = useRef<HTMLInputElement>(null);

  const rows = useMemo(() => file?.rows ?? parseBulkUpload(text), [file, text]);
  const stale = review === null || reviewedRows !== rows;
  const tooMany = rows.length > BULK_MAX_ROWS;
  const working = busy || isPending;

  async function handleFile(event: ChangeEvent<HTMLInputElement>) {
    const chosen = event.target.files?.[0];
    event.target.value = '';
    if (!chosen) return;
    const parsed = parseBulkUpload(await chosen.text(), chosen.name);
    if (parsed.length === 0) {
      toast.error(`${chosen.name} has no questions.`);
      return;
    }
    setFile({ name: chosen.name, rows: parsed });
    setReview(null);
    setResult(null);
  }

  function handleCheck() {
    if (rows.length === 0) {
      toast.error('Add at least one question.');
      return;
    }
    const checked = rows;
    startTransition(async () => {
      const response = await checkBulkProposalsAction({ sessionId: session.id, rows: checked });
      if (response.success && response.data) {
        setReview(response.data);
        setReviewedRows(checked);
        setChoices(Object.fromEntries(response.data.rows.map((row) => [row.index, defaultChoice(row)])));
        setResult(null);
      } else {
        toast.error(response.message ?? 'Failed to check the questions');
      }
    });
  }

  const chosen = useMemo(() => {
    const values = Object.values(choices);
    return {
      propose: values.filter((choice) => choice === PROPOSE).length,
      link: values.filter((choice) => choice.startsWith(LINK_PREFIX)).length,
    };
  }, [choices]);

  function handleApply() {
    if (!review) return;
    let order = nextDisplayOrder;
    const applied = review.rows.map((row) => {
      const choice = choices[row.index] ?? SKIP;
      const notes = row.notes ?? undefined;
      if (choice === PROPOSE) {
        return { choice: 'PROPOSE' as const, body: row.body ?? '', tags: row.tags, notes, displayOrder: order++ };
      }
      if (choice.startsWith(LINK_PREFIX)) {
        return { choice: 'LINK' as const, questionId: choice.slice(LINK_PREFIX.length), notes, displayOrder: order++ };
      }
      return { choice: 'SKIP' as const };
    });
    startTransition(async () => {
      const response = await applyBulkProposalsAction({ sessionId: session.id, rows: applied });
      if (response.success && response.data) {
        const summary = response.data;
        setResult(summary);
        setReview(null);
        setReviewedRows(null);
        if (summary.failed === 0) {
          setText('');
          setFile(null);
        }
        if (summary.proposed + summary.linked > 0) onApplied();
        const parts = [
          summary.proposed > 0 ? `${summary.proposed} sent for review` : null,
          summary.linked > 0 ? `${summary.linked} linked` : null,
          summary.failed > 0 ? `${summary.failed} failed` : null,
        ].filter(Boolean);
        (summary.failed > 0 ? toast.warning : toast.success)(parts.join(', ') || 'Nothing to add');
      } else {
        toast.error(response.message ?? 'Failed to add the questions');
      }
    });
  }

  function statusText(row: BulkCheckRow) {
    switch (row.action) {
      case 'DUPLICATE':
        return `Same as row ${(row.duplicateOfRow ?? 0) + 1}`;
      case 'BLOCKED':
        return `Names ${distinctNames(row, 'BLOCK')}. Move client details into the notes column and check again.`;
      case 'INVALID':
        return row.error ?? 'No question text';
      default:
        return null;
    }
  }

  const failures = result?.results.filter((r) => r.outcome === 'FAILED') ?? [];

  return (
    <div className="flex flex-col gap-3">
      {file ? (
        <div className="flex items-center gap-2 rounded-lg border border-border bg-muted/40 p-3 text-sm">
          <FileUpIcon className="h-4 w-4 shrink-0 text-muted-foreground" />
          <span className="min-w-0 flex-1 truncate">
            {file.name} &middot; {file.rows.length} {file.rows.length === 1 ? 'question' : 'questions'}
          </span>
          <Button
            type="button"
            variant="ghost"
            size="sm"
            disabled={working}
            onClick={() => {
              setFile(null);
              setReview(null);
            }}
          >
            <XIcon />
            Remove
          </Button>
        </div>
      ) : (
        <div className="space-y-1.5">
          <label className="text-xs font-medium text-muted-foreground" htmlFor="bulk-questions">
            Questions
          </label>
          <Textarea
            id="bulk-questions"
            value={text}
            onChange={(e) => setText(e.target.value)}
            placeholder={'One question per line. Paste from a spreadsheet to add topics and notes:\nquestion ⇥ topics ⇥ notes'}
            rows={6}
            className="font-mono text-xs"
          />
        </div>
      )}

      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <input ref={fileInput} type="file" accept=".csv,.tsv,.txt" className="hidden" onChange={handleFile} />
          <Button type="button" variant="outline" size="sm" disabled={working} onClick={() => fileInput.current?.click()}>
            <FileUpIcon />
            CSV file
          </Button>
          <span className={tooMany ? 'text-xs text-destructive' : 'text-xs text-muted-foreground'}>
            {rows.length} of {BULK_MAX_ROWS} rows
          </span>
        </div>
        <Button
          type="button"
          size="sm"
          variant={stale ? 'default' : 'outline'}
          disabled={working || rows.length === 0 || tooMany}
          onClick={handleCheck}
        >
          {isPending && stale ? <Loader2Icon className="animate-spin" /> : <SearchCheckIcon />}
          Check {rows.length > 0 ? rows.length : ''}
        </Button>
      </div>

      {review && !stale ? (
        <div className="flex flex-col gap-2">
          <span className="text-xs font-medium uppercase tracking-wide text-muted-foreground">Review list</span>
          {review.rows.map((row) => {
            const note = statusText(row);
            const warned = distinctNames(row, 'WARN');
            const canChoose = choosable(row);
            return (
              <div key={row.index} className="flex flex-col gap-2 rounded-lg border border-border bg-background p-3">
                <div className="flex items-start gap-3">
                  <span className="w-6 shrink-0 pt-0.5 text-right font-mono text-xs text-muted-foreground">
                    {row.index + 1}
                  </span>
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <p className="line-clamp-3 text-sm leading-relaxed">{row.body || '(empty)'}</p>
                    <div className="flex flex-wrap gap-1.5">
                      <Badge
                        variant={row.action === 'PROPOSE' ? 'default' : row.action === 'LINK' ? 'soft' : 'secondary'}
                        className={
                          row.action === 'BLOCKED' || row.action === 'INVALID'
                            ? 'border-destructive/40 bg-destructive/10 text-[10px] text-destructive'
                            : 'text-[10px]'
                        }
                      >
                        {ACTION_LABEL[row.action]}
                      </Badge>
                      {row.tags.map((tag) => (
                        <Badge key={tag} variant="outline" className="text-[10px]">
                          {tag}
                        </Badge>
                      ))}
                    </div>
                    {note ? <p className="text-xs text-muted-foreground">{note}</p> : null}
                    {warned ? (
                      <p className="text-xs text-amber-700 dark:text-amber-500">
                        Mentions {warned}, which is also a client name. The reviewer will see this.
                      </p>
                    ) : null}
                    {row.notes ? <p className="text-xs text-muted-foreground">Notes: {row.notes}</p> : null}
                  </div>
                </div>
                {canChoose ? (
                  <div className="pl-9">
                    <Select
                      value={choices[row.index] ?? SKIP}
                      onValueChange={(value) => setChoices((prev) => ({ ...prev, [row.index]: value }))}
                      disabled={working}
                    >
                      <SelectTrigger className="h-8 w-full text-xs">
                        <SelectValue />
                      </SelectTrigger>
                      <SelectContent>
                        {row.action === 'PROPOSE' ? <SelectItem value={PROPOSE}>Send for review</SelectItem> : null}
                        {row.matches
                          .filter((match) => match.body !== null)
                          .map((match) => {
                            const linked = linkedQuestionIds.has(match.id);
                            return (
                              <SelectItem key={match.id} value={LINK_PREFIX + match.id} disabled={linked}>
                                {linked ? 'Already linked: ' : match.sameText ? 'Link the same question: ' : 'Link instead: '}
                                {truncate(match.body ?? '', 70)}
                              </SelectItem>
                            );
                          })}
                        <SelectItem value={SKIP}>Skip</SelectItem>
                      </SelectContent>
                    </Select>
                  </div>
                ) : null}
              </div>
            );
          })}

          <div className="flex items-center justify-between gap-2 pt-1">
            <span className="text-xs text-muted-foreground">
              {chosen.propose} for review &middot; {chosen.link} to link &middot;{' '}
              {review.rows.length - chosen.propose - chosen.link} skipped
            </span>
            <Button type="button" size="sm" disabled={working || chosen.propose + chosen.link === 0} onClick={handleApply}>
              {isPending && !stale ? <Loader2Icon className="animate-spin" /> : <SendIcon />}
              Add to session
            </Button>
          </div>
        </div>
      ) : null}

      {failures.length > 0 ? (
        <div className="flex flex-col gap-1 rounded-lg border border-destructive/40 bg-destructive/10 p-3 text-xs">
          <span className="font-medium">Not added</span>
          {failures.map((failure) => (
            <p key={failure.index}>
              Row {failure.index + 1}: {failure.error ?? 'failed'}
            </p>
          ))}
        </div>
      ) : null}
    </div>
  );
}

export default BulkProposeForm;
