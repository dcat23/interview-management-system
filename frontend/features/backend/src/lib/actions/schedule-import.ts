import 'server-only';

import { withApi } from '@next-feature/client/server';
import api from '../config/client';
import { type ImportCsvResponse } from '../types/schedule-import';

/**
 * [import-csv]
 * next-feature@0.2.4
 */
export const importCsv = withApi(async (file: File) => {
  const formData = new FormData();
  formData.append('file', file);

  // multipart/form-data: axios sets the boundary for FormData bodies
  return api.post<ImportCsvResponse>('/imports/interview-schedule', formData);
}, {});
