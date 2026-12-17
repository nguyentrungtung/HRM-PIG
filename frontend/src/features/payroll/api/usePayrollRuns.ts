import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { useMe } from '../../identity';

type S = components['schemas'];
export type PayrollRunSummary = S['PayrollRunSummaryResponse'];
export type PayrollRunDetail = S['PayrollRunDetailResponse'];
export type PayrollRunStatus = S['PayrollRunStatus'];
export type PayrollCalcStatus = S['PayrollCalcStatus'];
export type PayslipSummary = S['PayslipSummaryResponse'];
export type PayslipSummaryPage = S['PayslipSummaryPage'];
export type PayslipDetail = S['PayslipDetailResponse'];
export type PayslipLine = S['PayslipLineDto'];
export type UpdateAdjustmentRequest = S['UpdateAdjustmentRequest'];
export type BankExportField = S['BankExportField'];
export type BankExportColumn = S['BankExportColumnDto'];
export type BankExportTemplate = S['BankExportTemplateResponse'];
export type SaveBankTemplateRequest = S['SaveBankTemplateRequest'];

function fail(response: Response, error: S['Problem'] | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Downloads a binary endpoint (Excel or PDF) and triggers browser file save. */
export async function downloadPayrollBinary(path: string, fallbackName: string): Promise<void> {
  const res = await globalThis.fetch(`${window.location.origin}/api/v1${path}`, {
    credentials: 'include',
  });
  if (!res.ok) {
    const body: unknown = await res.json().catch(() => undefined);
    fail(res, body as S['Problem'] | undefined);
  }
  const blob = await res.blob();
  if (typeof URL.createObjectURL !== 'function') return;
  const cd = res.headers.get('Content-Disposition') ?? '';
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = /filename="?([^";]+)"?/i.exec(cd)?.[1] ?? fallbackName;
  a.click();
  URL.revokeObjectURL(url);
}

export function usePayrollRuns(companyId: string | undefined): UseQueryResult<PayrollRunSummary[]> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'runs', companyId],
    enabled: Boolean(companyId) && Boolean(aid),
    queryFn: async () => {
      const r = await api.GET('/companies/{companyId}/payroll-runs', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return r.data ?? fail(r.response, r.error);
    },
  });
}

export function usePayrollRun(
  companyId: string | undefined,
  runId: string | undefined,
): UseQueryResult<PayrollRunDetail> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'run', companyId, runId],
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(aid),
    refetchInterval: (q) => {
      const st = q.state.data?.calcStatus;
      return st === 'PENDING' || st === 'CALCULATING' ? 2000 : false;
    },
    queryFn: async () => {
      const r = await api.GET('/companies/{companyId}/payroll-runs/{runId}', {
        params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
      });
      return r.data ?? fail(r.response, r.error);
    },
  });
}

export function useRunPayslips(
  companyId: string | undefined,
  runId: string | undefined,
  f: { q: string; page: number; size: number },
): UseQueryResult<PayslipSummaryPage> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'payslips', companyId, runId, f.q, f.page, f.size],
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(aid),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const r = await api.GET('/companies/{companyId}/payroll-runs/{runId}/payslips', {
        params: {
          path: { companyId: companyId ?? '', runId: runId ?? '' },
          query: { q: f.q.trim() || undefined, page: f.page, size: f.size },
        },
      });
      return r.data ?? fail(r.response, r.error);
    },
  });
}

export function useRunPayslip(
  companyId: string | undefined,
  runId: string | undefined,
  payslipId: string | undefined,
): UseQueryResult<PayslipDetail> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'payslip', companyId, runId, payslipId],
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(payslipId) && Boolean(aid),
    queryFn: async () => {
      const r = await api.GET('/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}', {
        params: {
          path: { companyId: companyId ?? '', runId: runId ?? '', payslipId: payslipId ?? '' },
        },
      });
      return r.data ?? fail(r.response, r.error);
    },
  });
}

export function useCreatePayrollRun(
  companyId: string | undefined,
): UseMutationResult<PayrollRunDetail, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (month: string) => {
      await ensureCsrf();
      const r = await api.POST('/companies/{companyId}/payroll-runs', {
        params: { path: { companyId: companyId ?? '' } },
        body: { month },
      });
      return r.data ?? fail(r.response, r.error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

type RunAction = 'recalculate' | 'submit' | 'withdraw' | 'close';

async function postAction(
  action: RunAction,
  companyId: string,
  runId: string,
  version: number | null,
): Promise<PayrollRunDetail> {
  const o = { params: { path: { companyId, runId } }, body: { version } };
  const r =
    action === 'recalculate'
      ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/recalculate', o)
      : action === 'submit'
        ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/submit', o)
        : action === 'withdraw'
          ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/withdraw', o)
          : await api.POST('/companies/{companyId}/payroll-runs/{runId}/close', o);
  return r.data ?? fail(r.response, r.error);
}

export function usePayrollRunAction(
  companyId: string | undefined,
  runId: string | undefined,
  action: RunAction,
): UseMutationResult<PayrollRunDetail, Error, number | null> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (version: number | null) => {
      await ensureCsrf();
      return postAction(action, companyId ?? '', runId ?? '', version);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

export function useReopenPayrollRun(
  companyId: string | undefined,
  runId: string | undefined,
): UseMutationResult<PayrollRunDetail, Error, { version: number; reason: string }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ version, reason }) => {
      await ensureCsrf();
      const r = await api.POST('/companies/{companyId}/payroll-runs/{runId}/reopen', {
        params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
        body: { version, reason },
      });
      return r.data ?? fail(r.response, r.error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

export function useUpdatePayslipAdjustment(
  companyId: string | undefined,
  runId: string | undefined,
): UseMutationResult<PayslipDetail, Error, { payslipId: string; body: UpdateAdjustmentRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ payslipId, body }) => {
      await ensureCsrf();
      const r = await api.PATCH(
        '/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}',
        { params: { path: { companyId: companyId ?? '', runId: runId ?? '', payslipId } }, body },
      );
      return r.data ?? fail(r.response, r.error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

export function useBankExportTemplates(
  companyId: string | undefined,
): UseQueryResult<BankExportTemplate[]> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'bankTemplates', companyId],
    enabled: Boolean(companyId) && Boolean(aid),
    queryFn: async () => {
      const r = await api.GET('/companies/{companyId}/payroll-bank-templates', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return r.data ?? fail(r.response, r.error);
    },
  });
}

export function useSaveBankTemplate(
  companyId: string | undefined,
): UseMutationResult<
  BankExportTemplate,
  Error,
  { templateId?: string; body: SaveBankTemplateRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ templateId, body }) => {
      await ensureCsrf();
      const cid = companyId ?? '';
      const r = templateId
        ? await api.PUT('/companies/{companyId}/payroll-bank-templates/{templateId}', {
            params: { path: { companyId: cid, templateId } },
            body,
          })
        : await api.POST('/companies/{companyId}/payroll-bank-templates', {
            params: { path: { companyId: cid } },
            body,
          });
      return r.data ?? fail(r.response, r.error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

export function useDeleteBankTemplate(
  companyId: string | undefined,
): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (templateId: string) => {
      await ensureCsrf();
      const r = await api.DELETE('/companies/{companyId}/payroll-bank-templates/{templateId}', {
        params: { path: { companyId: companyId ?? '', templateId } },
      });
      if (!r.response.ok) fail(r.response, r.error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}
