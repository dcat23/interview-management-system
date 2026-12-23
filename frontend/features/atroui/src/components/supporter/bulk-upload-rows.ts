import type { BulkProposalRow } from '@feature/base/server';

/** Header cells that mark a first row as column names rather than a question. */
const HEADERS = new Set(['question', 'questions', 'body', 'text']);

function splitTags(value: string | undefined): string[] | undefined {
  const tags = (value ?? '')
    .split(',')
    .map((tag) => tag.trim())
    .filter(Boolean);
  return tags.length > 0 ? tags : undefined;
}

/** Comma-separated values with double-quoted cells (quotes doubled inside), as spreadsheets export them. */
export function parseCsv(text: string): string[][] {
  const rows: string[][] = [];
  let row: string[] = [];
  let cell = '';
  let quoted = false;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quoted) {
      if (c === '"' && text[i + 1] === '"') {
        cell += '"';
        i++;
      } else if (c === '"') {
        quoted = false;
      } else {
        cell += c;
      }
    } else if (c === '"' && cell === '') {
      quoted = true;
    } else if (c === ',') {
      row.push(cell);
      cell = '';
    } else if (c === '\n' || c === '\r') {
      if (c === '\r' && text[i + 1] === '\n') i++;
      row.push(cell);
      rows.push(row);
      row = [];
      cell = '';
    } else {
      cell += c;
    }
  }
  if (cell !== '' || row.length > 0) {
    row.push(cell);
    rows.push(row);
  }
  return rows;
}

/** One row per line; tabs separate the columns, as cells pasted from a spreadsheet arrive. */
export function parseLines(text: string): string[][] {
  return text.split(/\r?\n/).map((line) => line.split('\t'));
}

/**
 * Upload rows from cells: question, then topics (comma-separated), then notes. Empty lines and a
 * header row are dropped. Blank questions with topics or notes are kept, so the review list can
 * point them out.
 */
export function toBulkRows(cells: string[][]): BulkProposalRow[] {
  const rows = cells.filter((row) => row.some((cell) => cell.trim() !== ''));
  if (rows.length > 0 && HEADERS.has((rows[0][0] ?? '').trim().toLowerCase())) {
    rows.shift();
  }
  return rows.map(([body = '', tags, notes]) => ({
    body: body.trim(),
    tags: splitTags(tags),
    notes: notes?.trim() || undefined,
  }));
}

/** CSV for a .csv file; otherwise lines with tab-separated columns. */
export function parseBulkUpload(text: string, fileName?: string): BulkProposalRow[] {
  const csv = fileName?.toLowerCase().endsWith('.csv') ?? false;
  return toBulkRows(csv ? parseCsv(text) : parseLines(text));
}
