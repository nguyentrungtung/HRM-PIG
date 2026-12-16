import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type LetterDirection = components['schemas']['LetterDirection'];
export type LetterStatus = components['schemas']['LetterStatus'];
export type LetterAssignmentStatus = components['schemas']['LetterAssignmentStatus'];
export type CorrespondenceAttachmentKind = components['schemas']['CorrespondenceAttachmentKind'];
export type CorrespondenceAttachmentResponse =
  components['schemas']['CorrespondenceAttachmentResponse'];
export type CorrespondenceRegisterResponse =
  components['schemas']['CorrespondenceRegisterResponse'];
export type CreateRegisterRequest = components['schemas']['CreateRegisterRequest'];
export type UpdateRegisterRequest = components['schemas']['UpdateRegisterRequest'];
export type RegisterIncomingRequest = components['schemas']['RegisterIncomingRequest'];
export type UpdateIncomingRequest = components['schemas']['UpdateIncomingRequest'];
export type AssignLetterRequest = components['schemas']['AssignLetterRequest'];
export type CompleteAssignmentRequest = components['schemas']['CompleteAssignmentRequest'];
export type LetterAssignmentResponse = components['schemas']['LetterAssignmentResponse'];
export type IncomingLetterSummary = components['schemas']['IncomingLetterSummaryResponse'];
export type IncomingLetterPage = components['schemas']['IncomingLetterPage'];
export type IncomingLetterDetail = components['schemas']['IncomingLetterDetailResponse'];
export type CreateOutgoingDraftRequest = components['schemas']['CreateOutgoingDraftRequest'];
export type UpdateOutgoingDraftRequest = components['schemas']['UpdateOutgoingDraftRequest'];
export type OutgoingActionRequest = components['schemas']['OutgoingActionRequest'];
export type PublishOutgoingRequest = components['schemas']['PublishOutgoingRequest'];
export type ApprovalStepResponse = components['schemas']['ApprovalStepResponse'];
export type OutgoingLetterSummary = components['schemas']['OutgoingLetterSummaryResponse'];
export type OutgoingLetterPage = components['schemas']['OutgoingLetterPage'];
export type OutgoingLetterDetail = components['schemas']['OutgoingLetterDetailResponse'];

type Problem = components['schemas']['Problem'];

export const MAX_CORRESPONDENCE_FILE_BYTES = 20 * 1024 * 1024;

export const INCOMING_STATUSES: readonly LetterStatus[] = ['NEW', 'IN_PROGRESS', 'COMPLETED'];
export const OUTGOING_STATUSES: readonly LetterStatus[] = [
  'DRAFT',
  'PENDING_APPROVAL',
  'NUMBERED',
  'PUBLISHED',
  'CANCELLED',
];

export interface IncomingFilter {
  registerId?: string;
  year?: number;
  status?: LetterStatus;
  overdueOnly?: boolean;
  q?: string;
}

export interface OutgoingFilter {
  registerId?: string;
  year?: number;
  status?: LetterStatus;
  mineOnly?: boolean;
  q?: string;
}

export const correspondenceKeys = {
  all: ['correspondence'] as const,
  registers: (companyId: string | undefined, direction?: LetterDirection, year?: number) =>
    ['correspondence', 'registers', companyId, direction, year] as const,
  incomingList: (
    companyId: string | undefined,
    filter: IncomingFilter,
    page: number,
    size: number,
  ) => ['correspondence', 'incoming', 'list', companyId, filter, page, size] as const,
  incomingOne: (id: string | undefined) => ['correspondence', 'incoming', 'one', id] as const,
  outgoingList: (
    companyId: string | undefined,
    filter: OutgoingFilter,
    page: number,
    size: number,
  ) => ['correspondence', 'outgoing', 'list', companyId, filter, page, size] as const,
  outgoingOne: (id: string | undefined) => ['correspondence', 'outgoing', 'one', id] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** URL to stream or download an attachment attached to a letter. */
export function correspondenceAttachmentUrl(letterId: string, attachmentId: string): string {
  return `${window.location.origin}/api/v1/correspondence/letters/${encodeURIComponent(letterId)}/attachments/${encodeURIComponent(attachmentId)}`;
}

export function useRegisters(
  companyId: string | undefined,
  direction?: LetterDirection,
  year?: number,
): UseQueryResult<CorrespondenceRegisterResponse[]> {
  return useQuery({
    queryKey: correspondenceKeys.registers(companyId, direction, year),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/correspondence/registers',
        {
          params: { path: { companyId: companyId ?? '' }, query: { direction, year } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useCreateRegister(
  companyId: string,
): UseMutationResult<CorrespondenceRegisterResponse, Error, CreateRegisterRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/correspondence/registers',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useUpdateRegister(): UseMutationResult<
  CorrespondenceRegisterResponse,
  Error,
  { id: string; body: UpdateRegisterRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/correspondence/registers/{id}', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useIncomingLetters(
  companyId: string | undefined,
  filter: IncomingFilter,
  page: number,
  size: number,
): UseQueryResult<IncomingLetterPage> {
  return useQuery({
    queryKey: correspondenceKeys.incomingList(companyId, filter, page, size),
    enabled: Boolean(companyId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/correspondence/incoming',
        {
          params: { path: { companyId: companyId ?? '' }, query: { ...filter, page, size } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useIncomingLetter(id: string | undefined): UseQueryResult<IncomingLetterDetail> {
  return useQuery({
    queryKey: correspondenceKeys.incomingOne(id),
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/correspondence/incoming/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useRegisterIncoming(
  companyId: string,
): UseMutationResult<IncomingLetterDetail, Error, RegisterIncomingRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/correspondence/incoming',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useUpdateIncoming(
  id: string,
): UseMutationResult<IncomingLetterDetail, Error, UpdateIncomingRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/correspondence/incoming/{id}', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useAssignIncoming(
  id: string,
): UseMutationResult<IncomingLetterDetail, Error, AssignLetterRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/correspondence/incoming/{id}/assign', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useCompleteAssignment(
  letterId: string,
): UseMutationResult<
  IncomingLetterDetail,
  Error,
  { assignmentId: string; body: CompleteAssignmentRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ assignmentId, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/correspondence/incoming/{id}/assignments/{assignmentId}/complete',
        { params: { path: { id: letterId, assignmentId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useOutgoingLetters(
  companyId: string | undefined,
  filter: OutgoingFilter,
  page: number,
  size: number,
): UseQueryResult<OutgoingLetterPage> {
  return useQuery({
    queryKey: correspondenceKeys.outgoingList(companyId, filter, page, size),
    enabled: Boolean(companyId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/correspondence/outgoing',
        {
          params: { path: { companyId: companyId ?? '' }, query: { ...filter, page, size } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useOutgoingLetter(id: string | undefined): UseQueryResult<OutgoingLetterDetail> {
  return useQuery({
    queryKey: correspondenceKeys.outgoingOne(id),
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/correspondence/outgoing/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useCreateOutgoingDraft(
  companyId: string,
): UseMutationResult<OutgoingLetterDetail, Error, CreateOutgoingDraftRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/correspondence/outgoing',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useUpdateOutgoingDraft(
  id: string,
): UseMutationResult<OutgoingLetterDetail, Error, UpdateOutgoingDraftRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/correspondence/outgoing/{id}', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useSubmitOutgoing(
  id: string,
): UseMutationResult<OutgoingLetterDetail, Error, OutgoingActionRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/correspondence/outgoing/{id}/submit', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useCancelOutgoing(
  id: string,
): UseMutationResult<OutgoingLetterDetail, Error, OutgoingActionRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/correspondence/outgoing/{id}/cancel', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function usePublishOutgoing(
  id: string,
): UseMutationResult<OutgoingLetterDetail, Error, PublishOutgoingRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/correspondence/outgoing/{id}/publish', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: correspondenceKeys.all }),
  });
}

export function useUploadCorrespondenceAttachment(
  companyId: string,
): UseMutationResult<
  CorrespondenceAttachmentResponse,
  Error,
  { file: File; kind: CorrespondenceAttachmentKind }
> {
  return useMutation({
    mutationFn: async ({ file, kind }) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const url = `${window.location.origin}/api/v1/companies/${encodeURIComponent(companyId)}/correspondence/attachments?kind=${encodeURIComponent(kind)}`;
      const req = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) {
        const problem = (await res.json().catch(() => undefined)) as Problem | undefined;
        fail(res, problem);
      }
      return (await res.json()) as CorrespondenceAttachmentResponse;
    },
  });
}
