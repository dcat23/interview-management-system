/**
 * [import-csv]
 * next-feature@0.2.4
 *
 * POST /imports/interview-schedule (multipart). Imports an interview
 * schedule CSV; each row reports its own outcome.
 */
export type ImportRowOutcome = 'IMPORTED' | 'UPDATED' | 'UNCHANGED' | 'FAILED';

export interface ImportRowResult {
  rowNumber: number;
  outcome: ImportRowOutcome;
  candidateId: string | null;
  processId: string | null;
  sessionId: string | null;
  warnings: string[];
  error: string | null;
}

export interface ImportSummaryResponse {
  totalRows: number;
  imported: number;
  updated: number;
  unchanged: number;
  failed: number;
  results: ImportRowResult[];
}

export type ImportCsvResponse = ImportSummaryResponse;
