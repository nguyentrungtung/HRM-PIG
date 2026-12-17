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
export type PayrollEmployeeOption = components['schemas']['PayrollEmployeeOption'];

type Problem = components['schemas']['Problem'];

export const payrollKeys = {
  all: ['payroll'] as const,
  variables: (accountId: string | undefined, companyId: string | undefined) =>
    ['payroll', accountId, 'variables', companyId] as const,
  activeFormula: (accountId: string | undefined, companyId: string | undefined) =>
    ['payroll', accountId, 'formula', 'active', companyId] as const,
  formulaHistory: (accountId: string | undefined, companyId: string | undefined, page: number) =>
    ['payroll', accountId, 'formula', 'history', companyId, page] as const,
  taxTables: (
    accountId: string | undefined,
    companyId: string | undefined,
    tableType?: TaxTableType,
  ) => ['payroll', accountId, 'taxTables', companyId, tableType ?? 'ALL'] as const,
  effectiveTaxTables: (
    accountId: string | undefined,
    companyId: string | undefined,
    month: string,
  ) => ['payroll', accountId, 'taxTables', 'effective', companyId, month] as const,
  overtimeRates: (accountId: string | undefined, companyId: string | undefined) =>
    ['payroll', accountId, 'overtime', companyId] as const,
  employees: (accountId: string | undefined, companyId: string | undefined, query: string) =>
    ['payroll', accountId, 'employees', companyId, query] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function usePayrollVariables(
  companyId: string | undefined,
): UseQueryResult<PayrollVariable[]> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.variables(accountId, companyId),
    enabled: Boolean(companyId) && Boolean(accountId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/payroll-variables', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function usePayrollEmployees(
  companyId: string | undefined,
  query: string,
): UseQueryResult<PayrollEmployeeOption[]> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.employees(accountId, companyId, query),
    enabled: Boolean(companyId) && Boolean(accountId),
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/payroll-employees', {
        params: { path: { companyId: companyId ?? '' }, query: { q: query || undefined } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useActiveFormulaSet(companyId: string | undefined): UseQueryResult<FormulaSet> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.activeFormula(accountId, companyId),
    enabled: Boolean(companyId) && Boolean(accountId),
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
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.formulaHistory(accountId, companyId, page),
    enabled: Boolean(companyId) && Boolean(accountId) && enabled,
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
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'formula'] });
    },
  });
}

export function useRestoreFormulaSet(
  companyId: string,
): UseMutationResult<FormulaSet, Error, string> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'formula'] });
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
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.taxTables(accountId, companyId, tableType),
    enabled: Boolean(companyId) && Boolean(accountId),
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
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.effectiveTaxTables(accountId, companyId, month),
    enabled: Boolean(companyId) && Boolean(accountId) && Boolean(month),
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
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'taxTables'] });
    },
  });
}

export function useUpdateTaxTable(
  companyId: string,
): UseMutationResult<TaxTable, Error, { tableId: string; body: TaxTableRequest }> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'taxTables'] });
    },
  });
}

export function useDeleteTaxTable(companyId: string): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'taxTables'] });
    },
  });
}

export function useOvertimeRates(companyId: string | undefined): UseQueryResult<OvertimeRates> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: payrollKeys.overtimeRates(accountId, companyId),
    enabled: Boolean(companyId) && Boolean(accountId),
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
  const accountId = useMe().data?.id;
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
      void qc.invalidateQueries({ queryKey: ['payroll', accountId, 'overtime'] });
    },
  });
}
