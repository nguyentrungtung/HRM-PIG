import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type RequestDetail = components['schemas']['Request'];
export type RequestSummary = components['schemas']['RequestSummary'];
export type RequestSummaryPage = components['schemas']['RequestSummaryPage'];
export type RequestStatus = components['schemas']['RequestStatus'];
export type StepState = components['schemas']['StepState'];
export type RequestStep = components['schemas']['RequestStep'];
export type SubmitRequestBody = components['schemas']['SubmitRequestRequest'];
type Problem = components['schemas']['Problem'];

export const REQUEST_STATUSES: readonly RequestStatus[] = [
  'PENDING',
  'IN_REVIEW',
  'APPROVED',
  'REJECTED',
  'CANCELLED',
];

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** My requests in the working company, newest first. */
export function useMyRequests(
  companyId: string | undefined,
  status: RequestStatus | undefined,
  page = 0,
  size = 20,
): UseQueryResult<RequestSummaryPage> {
  return useQuery({
    queryKey: ['requests', 'mine', companyId, status ?? null, page, size],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/requests/mine', {
        params: { path: { companyId: companyId ?? '' }, query: { status, page, size } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Open requests waiting for the caller at their current step. */
export function usePendingApprovals(
  companyId: string | undefined,
  page = 0,
  size = 20,
): UseQueryResult<RequestSummaryPage> {
  return useQuery({
    queryKey: ['requests', 'pending-approval', companyId, page, size],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/requests/pending-approval',
        {
          params: { path: { companyId: companyId ?? '' }, query: { page, size } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

/** One request with its frozen values and approval timeline. */
export function useRequest(id: string | undefined): UseQueryResult<RequestDetail> {
  return useQuery({
    queryKey: ['request', id],
    enabled: id !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/requests/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Sends a request in `companyId`. */
export function useSubmitRequest(
  companyId: string | undefined,
): UseMutationResult<RequestDetail, Error, SubmitRequestBody> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/companies/{companyId}/requests', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: (created) => {
      queryClient.setQueryData(['request', created.id], created);
      void queryClient.invalidateQueries({ queryKey: ['requests'] });
    },
  });
}

/** Approves the current waiting step of a request. */
export function useApproveRequest(): UseMutationResult<
  RequestDetail,
  Error,
  { id: string; version?: number | null }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, version }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/requests/{id}/approve', {
        params: { path: { id } },
        body: { version: version ?? null },
      });
      return data ?? fail(response, error);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['request', updated.id], updated);
      void queryClient.invalidateQueries({ queryKey: ['requests'] });
    },
  });
}

/** Rejects a request with a mandatory reason. */
export function useRejectRequest(): UseMutationResult<
  RequestDetail,
  Error,
  { id: string; reason: string; version?: number | null }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, reason, version }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/requests/{id}/reject', {
        params: { path: { id } },
        body: { reason, version: version ?? null },
      });
      return data ?? fail(response, error);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['request', updated.id], updated);
      void queryClient.invalidateQueries({ queryKey: ['requests'] });
    },
  });
}

/** HR takes back an approved request with a reason (TASK-036 AC36). */
export function useRevokeRequest(): UseMutationResult<
  RequestDetail,
  Error,
  { id: string; reason: string; version?: number | null }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, reason, version }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/requests/{id}/revoke', {
        params: { path: { id } },
        body: { reason, version: version ?? null },
      });
      return data ?? fail(response, error);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['request', updated.id], updated);
      void queryClient.invalidateQueries({ queryKey: ['requests'] });
    },
  });
}

/** Cancels an open request (submitter only). */
export function useCancelRequest(): UseMutationResult<
  RequestDetail,
  Error,
  { id: string; version?: number | null }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, version }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/requests/{id}/cancel', {
        params: { path: { id } },
        body: { version: version ?? null },
      });
      return data ?? fail(response, error);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['request', updated.id], updated);
      void queryClient.invalidateQueries({ queryKey: ['requests'] });
    },
  });
}
