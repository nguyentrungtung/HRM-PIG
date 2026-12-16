import { useMutation, type UseMutationResult } from '@tanstack/react-query';
import { ApiError, ensureCsrf, withCsrf } from './client';
import type { components } from './schema';

export type ImportResult = components['schemas']['ImportResult'];
export type ImportRowError = components['schemas']['ImportRowError'];
type Problem = components['schemas']['Problem'];

export const MAX_IMPORT_BYTES = 10 * 1024 * 1024;
export const ROWS_INVALID = 'COMMON_IMPORT_ROWS_INVALID';
export const FILE_INVALID = 'COMMON_IMPORT_FILE_INVALID';

async function post(path: string, body: BodyInit, json: boolean): Promise<Response> {
  await ensureCsrf();
  const headers: Record<string, string> = json ? { 'Content-Type': 'application/json' } : {};
  const request = withCsrf(
    new Request(`${window.location.origin}/api/v1${path}`, {
      method: 'POST',
      credentials: 'include',
      headers,
      body,
    }),
    document.cookie,
  );
  const response = await globalThis.fetch(request);
  if (!response.ok) {
    const problem = (await response.json().catch(() => undefined)) as Problem | undefined;
    const { code, ...properties } = problem ?? {};
    throw new ApiError(response.status, code, properties);
  }
  return response;
}

/** Uploads an all-or-nothing Excel import (TASK-036): every row written, or a 422 listing them. */
export function useExcelImport(path: string): UseMutationResult<ImportResult, Error, File> {
  return useMutation({
    mutationFn: async (file) => {
      const form = new FormData();
      form.append('file', file);
      const response = await post(path, form, false);
      return (await response.json()) as ImportResult;
    },
  });
}

/** The rows of a refused import, from its 422 answer; empty for any other failure. */
export function rowErrors(error: Error | null): ImportRowError[] {
  if (error instanceof ApiError && error.code === ROWS_INVALID) {
    const errors = error.properties.errors;
    return Array.isArray(errors) ? (errors as ImportRowError[]) : [];
  }
  return [];
}

/** Builds the error file of a refused import and saves it in the browser. */
export async function downloadErrorReport(errors: ImportRowError[]): Promise<void> {
  const response = await post('/import-error-reports', JSON.stringify({ errors }), true);
  const blob = await response.blob();
  if (typeof URL.createObjectURL !== 'function') return;
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = 'bao-cao-loi-nhap.xlsx';
  link.click();
  URL.revokeObjectURL(url);
}
