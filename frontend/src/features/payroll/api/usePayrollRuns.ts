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

export type PayrollRunSummary = components['schemas']['PayrollRunSummaryResponse'];
export type PayrollRunDetail = components['schemas']['PayrollRunDetailResponse'];
export type PayrollRunStatus = components['schemas']['PayrollRunStatus'];
export type PayrollCalcStatus = components['schemas']['PayrollCalcStatus'];
export type PayslipSummary = components['schemas']['PayslipSummaryResponse'];
export type PayslipSummaryPage = components['schemas']['PayslipSummaryPage'];
export type PayslipDetail = components['schemas']['PayslipDetailResponse'];
export type PayslipLine = components['schemas']['PayslipLineDto'];
export type UpdateAdjustmentRequest = components['schemas']['UpdateAdjustmentRequest'];
export type BankExportField = components['schemas']['BankExportField'];
export type BankExportColumn = components['schemas']['BankExportColumnDto'];
export type BankExportTemplate = components['schemas']['BankExportTemplateResponse'];
export type SaveBankTemplateRequest = components['schemas']['SaveBankTemplateRequest'];

type Problem = components['schemas']['Problem'];

export const payrollRunKeys = {
  runs: (accountId: string | undefined, companyId: string | undefined) =>
    ['payroll', accountId, 'runs', companyId] as const,
  run: (accountId: string | undefined, companyId: string | undefined, runId: string | undefined) =>
    ['payroll', accountId, 'run', companyId, runId] as const,
  payslips: (
    accountId: string | undefined,
    companyId: string | undefined,
    runId: string | undefined,
    filter: { q: string; page: number; size: number },
  ) =>
    [
      'payroll',
      accountId,
      'payslips',
      companyId,
      runId,
      filter.q,
      filter.page,
      filter.size,
    ] as const,
  payslip: (
    accountId: string | undefined,
    companyId: string | undefined,
    runId: string | undefined,
    payslipId: string | undefined,
  ) => ['payroll', accountId, 'payslip', companyId, runId, payslipId] as const,
  bankTemplates: (accountId: string | undefined, companyId: string | undefined) =>
    ['payroll', accountId, 'bankTemplates', companyId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Downloads a binary endpoint (Excel or PDF) and triggers browser file save. */
export async function downloadPayrollBinary(path: string, fallbackName: string): Promise<void> {
  const res = await globalThis.fetch(`${window.location.origin}/api/v1${path}`, {
    credentials: 'include',
  });
  if (!res.ok) {
    let body: Problem | undefined;
    try {
      body = (await res.json()) as Problem;
    } catch {
      body = undefined;
    }
    fail(res, body);
  }
  const blob = await res.blob();
  if (typeof URL.createObjectURL !== 'function') return;
  const cd = res.headers.get('Content-Disposition') ?? '';
  const match = /filename="?([^";]+)"?/i.exec(cd);
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = match?.[1] ?? fallbackName;
  a.click();
  URL.revokeObjectURL(url);
}

export function usePayrollRuns(companyId: string | undefined): UseQueryResult<PayrollRunSummary[]> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollRunKeys.runs(accountId, companyId),
    enabled: Boolean(companyId) && Boolean(accountId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/payroll-runs', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function usePayrollRun(
  companyId: string | undefined,
  runId: string | undefined,
): UseQueryResult<PayrollRunDetail> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollRunKeys.run(accountId, companyId, runId),
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(accountId),
    refetchInterval: (query) => {
      const status = query.state.data?.calcStatus;
      return status === 'PENDING' || status === 'CALCULATING' ? 2000 : false;
    },
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-runs/{runId}',
        { params: { path: { companyId: companyId ?? '', runId: runId ?? '' } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useRunPayslips(
  companyId: string | undefined,
  runId: string | undefined,
  filter: { q: string; page: number; size: number },
): UseQueryResult<PayslipSummaryPage> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollRunKeys.payslips(accountId, companyId, runId, filter),
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(accountId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-runs/{runId}/payslips',
        {
          params: {
            path: { companyId: companyId ?? '', runId: runId ?? '' },
            query: { q: filter.q.trim() || undefined, page: filter.page, size: filter.size },
          },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useRunPayslip(
  companyId: string | undefined,
  runId: string | undefined,
  payslipId: string | undefined,
): UseQueryResult<PayslipDetail> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollRunKeys.payslip(accountId, companyId, runId, payslipId),
    enabled: Boolean(companyId) && Boolean(runId) && Boolean(payslipId) && Boolean(accountId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}',
        {
          params: {
            path: { companyId: companyId ?? '', runId: runId ?? '', payslipId: payslipId ?? '' },
          },
        },
      );
      return data ?? fail(response, error);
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
      const { data, error, response } = await api.POST('/companies/{companyId}/payroll-runs', {
        params: { path: { companyId: companyId ?? '' } },
        body: { month },
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

type RunAction = 'recalculate' | 'submit' | 'withdraw' | 'close';

async function postRunAction(
  action: RunAction,
  companyId: string,
  runId: string,
  version: number | null,
): Promise<PayrollRunDetail> {
  const opts = { params: { path: { companyId, runId } }, body: { version } };
  const res =
    action === 'recalculate'
      ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/recalculate', opts)
      : action === 'submit'
        ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/submit', opts)
        : action === 'withdraw'
          ? await api.POST('/companies/{companyId}/payroll-runs/{runId}/withdraw', opts)
          : await api.POST('/companies/{companyId}/payroll-runs/{runId}/close', opts);
  return res.data ?? fail(res.response, res.error);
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
      return postRunAction(action, companyId ?? '', runId ?? '', version);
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
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-runs/{runId}/reopen',
        {
          params: { path: { companyId: companyId ?? '', runId: runId ?? '' } },
          body: { version, reason },
        },
      );
      return data ?? fail(response, error);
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
      const { data, error, response } = await api.PATCH(
        '/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}',
        {
          params: { path: { companyId: companyId ?? '', runId: runId ?? '', payslipId } },
          body,
        },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}

export function useBankExportTemplates(
  companyId: string | undefined,
): UseQueryResult<BankExportTemplate[]> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollRunKeys.bankTemplates(accountId, companyId),
    enabled: Boolean(companyId) && Boolean(accountId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-bank-templates',
        { params: { path: { companyId: companyId ?? '' } } },
      );
      return data ?? fail(response, error);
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
      if (templateId) {
        const { data, error, response } = await api.PUT(
          '/companies/{companyId}/payroll-bank-templates/{templateId}',
          { params: { path: { companyId: companyId ?? '', templateId } }, body },
        );
        return data ?? fail(response, error);
      }
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-bank-templates',
        { params: { path: { companyId: companyId ?? '' } }, body },
      );
      return data ?? fail(response, error);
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
      const { error, response } = await api.DELETE(
        '/companies/{companyId}/payroll-bank-templates/{templateId}',
        { params: { path: { companyId: companyId ?? '', templateId } } },
      );
      if (!response.ok) fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: ['payroll'] }),
  });
}
