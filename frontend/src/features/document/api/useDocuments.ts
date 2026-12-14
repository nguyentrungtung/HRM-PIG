import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type DocumentType = components['schemas']['DocumentTypeResponse'];
export type DocumentTypeRequest = components['schemas']['DocumentTypeRequest'];
export type EmployeeDocument = components['schemas']['EmployeeDocumentResponse'];
export type DownloadUrl = components['schemas']['DownloadUrlResponse'];
export type ExpiringDocument = components['schemas']['ExpiringDocumentResponse'];
type Problem = components['schemas']['Problem'];

/** Upload limit per file (BR-22, TASK-063) — same as the backend `app.document.max-file-size`. */
export const MAX_DOCUMENT_BYTES = 200 * 1024 * 1024;

/** Extensions the file picker offers (BR-22); the backend still checks the content of each file. */
export const DOCUMENT_ACCEPT = [
  '.pdf',
  '.jpg',
  '.jpeg',
  '.png',
  '.heic',
  '.heif',
  '.webp',
  '.gif',
  '.bmp',
  '.tif',
  '.tiff',
  '.doc',
  '.docx',
  '.xls',
  '.xlsx',
  '.ppt',
  '.pptx',
  '.odt',
  '.ods',
  '.odp',
  '.rtf',
  '.txt',
  '.csv',
  '.zip',
  '.rar',
  '.7z',
].join(',');

export const documentKeys = {
  types: (companyId: string | undefined, includeInactive: boolean) =>
    ['document', 'types', companyId, includeInactive] as const,
  employeeDocs: (employeeId: string | undefined, docTypeId?: string) =>
    ['document', 'employee', employeeId, docTypeId ?? 'all'] as const,
  expiring: (companyId: string | undefined, days: number) =>
    ['document', 'expiring', companyId, days] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useDocumentTypes(
  companyId: string | undefined,
  includeInactive = false,
): UseQueryResult<DocumentType[]> {
  return useQuery({
    queryKey: documentKeys.types(companyId, includeInactive),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/document-types', {
        params: { query: { companyId: companyId ?? '', includeInactive } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useCreateDocumentType(
  companyId: string,
): UseMutationResult<DocumentType, Error, DocumentTypeRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body: DocumentTypeRequest) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/document-types', {
        params: { query: { companyId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['document', 'types'] }),
  });
}

export function useUpdateDocumentType(): UseMutationResult<
  DocumentType,
  Error,
  { id: string; body: DocumentTypeRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (args: { id: string; body: DocumentTypeRequest }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/document-types/{id}', {
        params: { path: { id: args.id } },
        body: args.body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['document', 'types'] }),
  });
}

export function useDeleteDocumentType(): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/document-types/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['document', 'types'] }),
  });
}

export function useEmployeeDocuments(
  employeeId: string | undefined,
  docTypeId?: string,
): UseQueryResult<EmployeeDocument[]> {
  return useQuery({
    queryKey: documentKeys.employeeDocs(employeeId, docTypeId),
    enabled: Boolean(employeeId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees/{employeeId}/documents', {
        params: {
          path: { employeeId: employeeId ?? '' },
          query: docTypeId ? { docTypeId } : {},
        },
      });
      return data ?? fail(response, error);
    },
  });
}

export interface UploadDocumentInput {
  docTypeId: string;
  file: File;
  issuedDate?: string;
  expiresAt?: string;
  note?: string;
}

export function useUploadEmployeeDocument(
  employeeId: string,
): UseMutationResult<EmployeeDocument, Error, UploadDocumentInput> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (input: UploadDocumentInput) => {
      if (input.file.size > MAX_DOCUMENT_BYTES) {
        throw new ApiError(400, 'DOC_FILE_TOO_LARGE', { detail: 'File exceeds 200 MB limit' });
      }
      await ensureCsrf();
      const params = new URLSearchParams({ docTypeId: input.docTypeId });
      if (input.issuedDate) {
        params.set('issuedDate', input.issuedDate);
      }
      if (input.expiresAt) {
        params.set('expiresAt', input.expiresAt);
      }
      if (input.note?.trim()) {
        params.set('note', input.note.trim());
      }
      const form = new FormData();
      form.append('file', input.file);
      const url = `${window.location.origin}/api/v1/employees/${encodeURIComponent(employeeId)}/documents?${params.toString()}`;
      const req = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) {
        const problem = (await res.json().catch(() => undefined)) as Problem | undefined;
        fail(res, problem);
      }
      return (await res.json()) as EmployeeDocument;
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['document'] }),
  });
}

export function useDeleteEmployeeDocument(): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id: string) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/documents/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['document'] }),
  });
}

export function useExpiringDocuments(
  companyId: string | undefined,
  days: number,
): UseQueryResult<ExpiringDocument[]> {
  return useQuery({
    queryKey: documentKeys.expiring(companyId, days),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/documents/expiring', {
        params: { query: { companyId: companyId ?? '', days } },
      });
      return data ?? fail(response, error);
    },
  });
}

export async function fetchDocumentDownloadUrl(id: string): Promise<DownloadUrl> {
  const { data, error, response } = await api.GET('/documents/{id}/download-url', {
    params: { path: { id } },
  });
  return data ?? fail(response, error);
}
