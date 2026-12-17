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

function unwrap<T>(r: { data?: T; error?: S['Problem']; response: Response }): T {
  return r.data ?? fail(r.response, r.error);
}

type Mut<T, V> = UseMutationResult<T, Error, V>;
function usePayrollMut<T, V>(fn: (v: V) => Promise<T>): Mut<T, V> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (v: V) => {
      await ensureCsrf();
      return fn(v);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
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
    queryFn: async () =>
      unwrap(
        await api.GET('/companies/{companyId}/payroll-runs', {
          params: { path: { companyId: companyId ?? '' } },
        }),
      ),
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
    queryFn: async () =>
      unwrap(
        await api.GET('/companies/{companyId}/payroll-runs/{runId}', {
          params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
        }),
      ),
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
    queryFn: async () =>
      unwrap(
        await api.GET('/companies/{companyId}/payroll-runs/{runId}/payslips', {
          params: {
            path: { companyId: companyId ?? '', runId: runId ?? '' },
            query: { q: f.q.trim() || undefined, page: f.page, size: f.size },
          },
        }),
      ),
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
    queryFn: async () =>
      unwrap(
        await api.GET('/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}', {
          params: {
            path: { companyId: companyId ?? '', runId: runId ?? '', payslipId: payslipId ?? '' },
          },
        }),
      ),
  });
}

export function useCreatePayrollRun(companyId: string | undefined): Mut<PayrollRunDetail, string> {
  return usePayrollMut(async (month: string) =>
    unwrap(
      await api.POST('/companies/{companyId}/payroll-runs', {
        params: { path: { companyId: companyId ?? '' } },
        body: { month },
      }),
    ),
  );
}

type RunAction = 'recalculate' | 'submit' | 'withdraw' | 'close';

export function usePayrollRunAction(
  companyId: string | undefined,
  runId: string | undefined,
  action: RunAction,
): Mut<PayrollRunDetail, number | null> {
  return usePayrollMut(async (version: number | null) => {
    const o = {
      params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
      body: { version },
    };
    if (action === 'recalculate')
      return unwrap(await api.POST('/companies/{companyId}/payroll-runs/{runId}/recalculate', o));
    if (action === 'submit')
      return unwrap(await api.POST('/companies/{companyId}/payroll-runs/{runId}/submit', o));
    if (action === 'withdraw')
      return unwrap(await api.POST('/companies/{companyId}/payroll-runs/{runId}/withdraw', o));
    return unwrap(await api.POST('/companies/{companyId}/payroll-runs/{runId}/close', o));
  });
}

export function useReopenPayrollRun(
  companyId: string | undefined,
  runId: string | undefined,
): Mut<PayrollRunDetail, { version: number; reason: string }> {
  return usePayrollMut(async ({ version, reason }: { version: number; reason: string }) =>
    unwrap(
      await api.POST('/companies/{companyId}/payroll-runs/{runId}/reopen', {
        params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
        body: { version, reason },
      }),
    ),
  );
}

export function useUpdatePayslipAdjustment(
  companyId: string | undefined,
  runId: string | undefined,
): Mut<PayslipDetail, { payslipId: string; body: UpdateAdjustmentRequest }> {
  return usePayrollMut(
    async ({ payslipId, body }: { payslipId: string; body: UpdateAdjustmentRequest }) =>
      unwrap(
        await api.PATCH('/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}', {
          params: { path: { companyId: companyId ?? '', runId: runId ?? '', payslipId } },
          body,
        }),
      ),
  );
}

export function useBankExportTemplates(
  companyId: string | undefined,
): UseQueryResult<BankExportTemplate[]> {
  const aid = useMe().data?.id;
  return useQuery({
    queryKey: ['payroll', aid, 'bankTemplates', companyId],
    enabled: Boolean(companyId) && Boolean(aid),
    queryFn: async () =>
      unwrap(
        await api.GET('/companies/{companyId}/payroll-bank-templates', {
          params: { path: { companyId: companyId ?? '' } },
        }),
      ),
  });
}

export function useSaveBankTemplate(
  companyId: string | undefined,
): Mut<BankExportTemplate, { templateId?: string; body: SaveBankTemplateRequest }> {
  return usePayrollMut(
    async ({ templateId, body }: { templateId?: string; body: SaveBankTemplateRequest }) => {
      const cid = companyId ?? '';
      return unwrap(
        templateId
          ? await api.PUT('/companies/{companyId}/payroll-bank-templates/{templateId}', {
              params: { path: { companyId: cid, templateId } },
              body,
            })
          : await api.POST('/companies/{companyId}/payroll-bank-templates', {
              params: { path: { companyId: cid } },
              body,
            }),
      );
    },
  );
}

export function useDeleteBankTemplate(companyId: string | undefined): Mut<void, string> {
  return usePayrollMut(async (templateId: string) => {
    const r = await api.DELETE('/companies/{companyId}/payroll-bank-templates/{templateId}', {
      params: { path: { companyId: companyId ?? '', templateId } },
    });
    if (!r.response.ok) fail(r.response, r.error);
  });
}
