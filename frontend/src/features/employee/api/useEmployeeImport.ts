import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, withCsrf, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type EmployeeImportJob = components['schemas']['EmployeeImportJob'];
export type ImportCellError = components['schemas']['ImportCellError'];
type Problem = components['schemas']['Problem'];

export const MAX_IMPORT_BYTES = 10 * 1024 * 1024;
const POLL_MS = 1000;

export const importUrls = {
  template: '/api/v1/employees/import-template',
  errors: (id: string): string => `/api/v1/employees/imports/${encodeURIComponent(id)}/errors`,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Uploads the file; the import then runs in the background (US-06, NFR-06). */
export function useStartImport(): UseMutationResult<
  EmployeeImportJob,
  Error,
  { companyId: string; file: File }
> {
  return useMutation({
    mutationFn: async ({ companyId, file }) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const url = `${window.location.origin}/api/v1/employees/imports?companyId=${encodeURIComponent(companyId)}`;
      const request = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const response = await globalThis.fetch(request);
      if (!response.ok) {
        fail(response, (await response.json().catch(() => undefined)) as Problem | undefined);
      }
      return (await response.json()) as EmployeeImportJob;
    },
  });
}

/** The import, polled every second until it has finished. */
export function useImportJob(id: string | undefined): UseQueryResult<EmployeeImportJob> {
  const qc = useQueryClient();
  return useQuery({
    queryKey: ['employee-import', id],
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees/imports/{id}', {
        params: { path: { id: id ?? '' } },
      });
      const job = data ?? fail(response, error);
      if (job.status === 'SUCCEEDED') {
        await qc.invalidateQueries({ queryKey: ['employee'] });
      }
      return job;
    },
    refetchInterval: (query) => {
      if (query.state.status === 'error') return false; // a 404/500 will not heal by polling
      const status = query.state.data?.status;
      return status === 'SUCCEEDED' || status === 'FAILED' ? false : POLL_MS;
    },
  });
}
