import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type PayrollVariable = components['schemas']['PayrollVariable'];
export type FormulaItemKind = components['schemas']['FormulaItemKind'];
export type FormulaItemRequest = components['schemas']['FormulaItemRequest'];
export type FormulaItemResponse = components['schemas']['FormulaItemResponse'];
export type FormulaSet = components['schemas']['FormulaSet'];
export type FormulaSetPage = components['schemas']['FormulaSetPage'];
export type FormulaSetSummary = FormulaSetPage['content'][number];
export type SaveFormulaSetRequest = components['schemas']['SaveFormulaSetRequest'];
export type DryRunRequest = components['schemas']['DryRunRequest'];
export type DryRunResponse = components['schemas']['DryRunResponse'];
export type DryRunItem = DryRunResponse['items'][number];
export type TaxTableType = components['schemas']['TaxTableType'];
export type TaxTable = components['schemas']['TaxTable'];
export type TaxTableRequest = components['schemas']['TaxTableRequest'];
export type EffectiveTaxTablesResponse = components['schemas']['EffectiveTaxTablesResponse'];
export type OvertimeRates = components['schemas']['OvertimeRates'];
export type OvertimeRatesRequest = components['schemas']['OvertimeRatesRequest'];
export type InsuranceItemPayload = components['schemas']['InsuranceItemPayload'];
export type PitBracketPayload = components['schemas']['PitBracketPayload'];

type Problem = components['schemas']['Problem'];

export const payrollKeys = {
  all: ['payroll'] as const,
  variables: (companyId: string | undefined) => ['payroll', 'variables', companyId] as const,
  activeFormula: (companyId: string | undefined) =>
    ['payroll', 'formula', 'active', companyId] as const,
  formulaHistory: (companyId: string | undefined, page: number) =>
    ['payroll', 'formula', 'history', companyId, page] as const,
  taxTables: (companyId: string | undefined, tableType?: TaxTableType) =>
    ['payroll', 'taxTables', companyId, tableType ?? 'ALL'] as const,
  effectiveTaxTables: (companyId: string | undefined, month: string) =>
    ['payroll', 'taxTables', 'effective', companyId, month] as const,
  overtimeRates: (companyId: string | undefined) => ['payroll', 'overtime', companyId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function usePayrollVariables(
  companyId: string | undefined,
): UseQueryResult<PayrollVariable[]> {
  return useQuery({
    queryKey: payrollKeys.variables(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/payroll-variables', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useActiveFormulaSet(companyId: string | undefined): UseQueryResult<FormulaSet> {
  return useQuery({
    queryKey: payrollKeys.activeFormula(companyId),
    enabled: Boolean(companyId),
    retry: (count, err) => !(err instanceof ApiError && err.status === 404) && count < 1,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-formula-sets/active',
        { params: { path: { companyId: companyId ?? '' } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useFormulaSetHistory(
  companyId: string | undefined,
  page: number,
  enabled = true,
): UseQueryResult<FormulaSetPage> {
  return useQuery({
    queryKey: payrollKeys.formulaHistory(companyId, page),
    enabled: Boolean(companyId) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-formula-sets',
        { params: { path: { companyId: companyId ?? '' }, query: { page, size: 20 } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useSaveFormulaSet(
  companyId: string,
): UseMutationResult<FormulaSet, Error, SaveFormulaSetRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-formula-sets',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payroll', 'formula'] });
    },
  });
}

export function useRestoreFormulaSet(
  companyId: string,
): UseMutationResult<FormulaSet, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (formulaSetId) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-formula-sets/{formulaSetId}/restore',
        { params: { path: { companyId, formulaSetId } } },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payroll', 'formula'] });
    },
  });
}

export function useDryRunFormula(
  companyId: string,
): UseMutationResult<DryRunResponse, Error, DryRunRequest> {
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-formula-sets/dry-run',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useTaxTables(
  companyId: string | undefined,
  tableType?: TaxTableType,
): UseQueryResult<TaxTable[]> {
  return useQuery({
    queryKey: payrollKeys.taxTables(companyId, tableType),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/payroll-tax-tables', {
        params: { path: { companyId: companyId ?? '' }, query: { tableType } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useEffectiveTaxTables(
  companyId: string | undefined,
  month: string,
): UseQueryResult<EffectiveTaxTablesResponse> {
  return useQuery({
    queryKey: payrollKeys.effectiveTaxTables(companyId, month),
    enabled: Boolean(companyId) && Boolean(month),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-tax-tables/effective',
        { params: { path: { companyId: companyId ?? '' }, query: { month } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useCreateTaxTable(
  companyId: string,
): UseMutationResult<TaxTable, Error, TaxTableRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/payroll-tax-tables',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payroll', 'taxTables'] });
    },
  });
}

export function useUpdateTaxTable(
  companyId: string,
): UseMutationResult<TaxTable, Error, { tableId: string; body: TaxTableRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ tableId, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT(
        '/companies/{companyId}/payroll-tax-tables/{tableId}',
        { params: { path: { companyId, tableId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payroll', 'taxTables'] });
    },
  });
}

export function useDeleteTaxTable(companyId: string): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (tableId) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE(
        '/companies/{companyId}/payroll-tax-tables/{tableId}',
        { params: { path: { companyId, tableId } } },
      );
      if (error || response.status >= 400) {
        fail(response, error);
      }
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: ['payroll', 'taxTables'] });
    },
  });
}

export function useOvertimeRates(companyId: string | undefined): UseQueryResult<OvertimeRates> {
  return useQuery({
    queryKey: payrollKeys.overtimeRates(companyId),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/payroll-overtime-rates',
        { params: { path: { companyId: companyId ?? '' } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useUpdateOvertimeRates(
  companyId: string,
): UseMutationResult<OvertimeRates, Error, OvertimeRatesRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT(
        '/companies/{companyId}/payroll-overtime-rates',
        { params: { path: { companyId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({ queryKey: payrollKeys.overtimeRates(companyId) });
    },
  });
}
