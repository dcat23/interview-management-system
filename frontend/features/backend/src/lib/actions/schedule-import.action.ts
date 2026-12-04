'use server';

import { importCsv } from './schedule-import';

/**
 * [import-csv]
 * next-feature@0.2.4
 */
export async function importCsvAction(file: File) {
  return importCsv(file);
}
