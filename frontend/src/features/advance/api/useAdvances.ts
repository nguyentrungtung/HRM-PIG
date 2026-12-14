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

export type AdvanceCategory = components['schemas']['AdvanceCategory'];
export type AdvanceStatus = components['schemas']['AdvanceStatus'];
export type PaymentMethod = components['schemas']['PaymentMethod'];
export type AdvanceSummary = components['schemas']['AdvanceSummaryResponse'];
export type AdvanceDetail = components['schemas']['AdvanceDetailResponse'];
export type AdvancePage = components['schemas']['AdvancePage'];
export type AdvanceReceipt = components['schemas']['AdvanceReceiptResponse'];
export type SettlementLine = components['schemas']['SettlementLineResponse'];
export type AdvanceStep = components['schemas']['AdvanceStepResponse'];
export type AdvanceSettings = components['schemas']['AdvanceSettingsResponse'];
export type UnsettledSummary = components['schemas']['UnsettledSummaryResponse'];

export type SubmitAdvanceRequest = components['schemas']['SubmitAdvanceRequest'];
export type DisburseAdvanceRequest = components['schemas']['DisburseAdvanceRequest'];
export type SubmitSettlementRequest = components['schemas']['SubmitSettlementRequest'];
export type ReturnSettlementRequest = components['schemas']['ReturnSettlementRequest'];
export type ConfirmSettlementRequest = components['schemas']['ConfirmSettlementRequest'];
export type CreateSettlementAssetRequest = components['schemas']['CreateSettlementAssetRequest'];
export type AdvanceVersionRequest = components['schemas']['AdvanceVersionRequest'];
export type AdvanceSettingsRequest = components['schemas']['AdvanceSettingsRequest'];

type Problem = components['schemas']['Problem'];

export const ADVANCE_CATEGORIES: readonly AdvanceCategory[] = [
  'STATIONERY',
  'SUPPLIES',
  'FEES',
  'EQUIPMENT',
  'OTHER',
];

export const ADVANCE_STATUSES: readonly AdvanceStatus[] = [
  'PENDING_APPROVAL',
  'REJECTED',
  'CANCELLED',
  'PENDING_DISBURSEMENT',
  'DISBURSED',
  'PENDING_CONFIRMATION',
  'SETTLED',
];

export const PAYMENT_METHODS: readonly PaymentMethod[] = ['CASH', 'BANK_TRANSFER'];

export const MAX_RECEIPT_BYTES = 10 * 1024 * 1024;

export interface AdvanceFilter {
  status?: AdvanceStatus;
  category?: AdvanceCategory;
  unsettledOnly?: boolean;
  overdueOnly?: boolean;
  q?: string;
}

export const advanceKeys = {
  all: ['advance'] as const,
  settings: (companyId: string | undefined) => ['advance', 'settings', companyId] as const,
  unsettled: (companyId: string | undefined) => ['advance', 'unsettled', companyId] as const,
  list: (companyId: string | undefined, filter: AdvanceFilter, page: number, size: number) =>
    ['advance', 'list', companyId, filter, page, size] as const,
  one: (id: string | undefined) => ['advance', 'one', id] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** URL to stream/download a receipt attachment (backend enforces permission check). */
export function advanceReceiptUrl(advanceId: string, attachmentId: string): string {
  return `${window.location.origin}/api/v1/advances/${encodeURIComponent(advanceId)}/receipts/${encodeURIComponent(attachmentId)}`;
}

export function useAdvanceSettings(companyId: string | undefined): UseQueryResult<AdvanceSettings> {
  return useQuery({
    queryKey: advanceKeys.settings(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/advance-settings', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useUpdateAdvanceSettings(
  companyId: string,
): UseMutationResult<AdvanceSettings, Error, AdvanceSettingsRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/companies/{companyId}/advance-settings', {
        params: { path: { companyId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useUnsettledSummary(
  companyId: string | undefined,
  enabled = true,
): UseQueryResult<UnsettledSummary> {
  return useQuery({
    queryKey: advanceKeys.unsettled(companyId),
    enabled: Boolean(companyId) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/advances/unsettled-summary',
        { params: { path: { companyId: companyId ?? '' } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useAdvances(
  companyId: string | undefined,
  filter: AdvanceFilter,
  page: number,
  size: number,
): UseQueryResult<AdvancePage> {
  return useQuery({
    queryKey: advanceKeys.list(companyId, filter, page, size),
    enabled: Boolean(companyId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/advances', {
        params: {
          path: { companyId: companyId ?? '' },
          query: { ...filter, page, size },
        },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAdvance(id: string | undefined): UseQueryResult<AdvanceDetail> {
  return useQuery({
    queryKey: advanceKeys.one(id),
    enabled: Boolean(id),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/advances/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useSubmitAdvance(
  companyId: string,
): UseMutationResult<AdvanceDetail, Error, SubmitAdvanceRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/companies/{companyId}/advances', {
        params: { path: { companyId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useCancelAdvance(
  id: string,
): UseMutationResult<AdvanceDetail, Error, AdvanceVersionRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/advances/{id}/cancel', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useDisburseAdvance(
  id: string,
): UseMutationResult<AdvanceDetail, Error, DisburseAdvanceRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/advances/{id}/disburse', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useUploadAdvanceReceipt(
  id: string,
): UseMutationResult<AdvanceReceipt, Error, File> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (file) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', file);
      const url = `${window.location.origin}/api/v1/advances/${encodeURIComponent(id)}/receipts`;
      const req = withCsrf(
        new Request(url, { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) {
        const problem = (await res.json().catch(() => undefined)) as Problem | undefined;
        fail(res, problem);
      }
      return (await res.json()) as AdvanceReceipt;
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.one(id) }),
  });
}

export function useSubmitSettlement(
  id: string,
): UseMutationResult<AdvanceDetail, Error, SubmitSettlementRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/advances/{id}/settlement', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useReturnSettlement(
  id: string,
): UseMutationResult<AdvanceDetail, Error, ReturnSettlementRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/advances/{id}/settlement/return', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useConfirmSettlement(
  id: string,
): UseMutationResult<AdvanceDetail, Error, ConfirmSettlementRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/advances/{id}/settlement/confirm', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}

export function useCreateAssetFromLine(
  id: string,
): UseMutationResult<AdvanceDetail, Error, { lineId: string; body: CreateSettlementAssetRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ lineId, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/advances/{id}/settlement-lines/{lineId}/asset',
        {
          params: { path: { id, lineId } },
          body,
        },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: advanceKeys.all }),
  });
}
