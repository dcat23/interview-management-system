'use client';

import { useMutation } from '@tanstack/react-query';
import { ApiError } from '@next-feature/client';
import { importCsvAction } from '../../lib/actions/schedule-import.action';

export function useImportCsv() {
  return useMutation({
    mutationFn: async (file: File) => {
      const response = await importCsvAction(file);

      if (!response.success) {
        throw ApiError.of(response.error);
      }

      return response.data;
    },
  });
}
