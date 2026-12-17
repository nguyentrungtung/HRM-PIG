import {
  keepPreviousData,
  useMutation,
  useQuery,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type AuditAction = components['schemas']['AuditAction'];
export type AuditEntityType = components['schemas']['AuditEntityType'];
export type AuditLogItem = components['schemas']['AuditLogItem'];
export type AuditLogPageResponse = components['schemas']['AuditLogPageResponse'];
export type CompanyHeadcountItem = components['schemas']['CompanyHeadcountItem'];
export type UnitHeadcountItem = components['schemas']['UnitHeadcountItem'];
export type HeadcountReportResponse = components['schemas']['HeadcountReportResponse'];
export type HrDashboardResponse = components['schemas']['HrDashboardResponse'];
export type ExpiringContractsWidget = components['schemas']['ExpiringContractsWidget'];
export type ExpiringDocumentsWidget = components['schemas']['ExpiringDocumentsWidget'];
export type BirthdaysWidget = components['schemas']['BirthdaysWidget'];
export type PendingRequestsWidget = components['schemas']['PendingRequestsWidget'];
export type DashboardExpiringContractItem = components['schemas']['DashboardExpiringContractItem'];
export type DashboardExpiringDocumentItem = components['schemas']['DashboardExpiringDocumentItem'];
export type DashboardBirthdayItem = components['schemas']['DashboardBirthdayItem'];
export type DashboardPendingRequestItem = components['schemas']['DashboardPendingRequestItem'];
export type UnitStructureItem = components['schemas']['UnitStructureItem'];
export type MonthlyHeadcountTrendPoint = components['schemas']['MonthlyHeadcountTrendPoint'];
type Problem = components['schemas']['Problem'];

export interface HrDashboardFilters {
  month: string;
  companyId?: string;
  unitId?: string;
}

export interface AuditLogFilters {
  companyId?: string;
  actorId?: string;
  systemOnly?: boolean;
  entityType?: AuditEntityType;
  entityId?: string;
  employeeId?: string;
  action?: AuditAction;
  from?: string;
  to?: string;
  page?: number;
  size?: number;
}

export const reportingKeys = {
  all: ['reporting'] as const,
  auditLogs: (filters: AuditLogFilters) => [...reportingKeys.all, 'auditLogs', filters] as const,
  headcount: (month: string, companyId?: string) =>
    [...reportingKeys.all, 'headcount', month, companyId ?? ''] as const,
  headcountUnits: (companyId: string, month: string) =>
    [...reportingKeys.all, 'headcountUnits', companyId, month] as const,
  dashboard: (filters: HrDashboardFilters) =>
    [
      ...reportingKeys.all,
      'dashboard',
      filters.month,
      filters.companyId ?? '',
      filters.unitId ?? '',
    ] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

function buildSearchParams(entries: Record<string, string | boolean | number | undefined>): string {
  const params = new URLSearchParams();
  for (const [key, val] of Object.entries(entries)) {
    if (val !== undefined && val !== '') {
      params.set(key, String(val));
    }
  }
  const qs = params.toString();
  return qs ? `?${qs}` : '';
}

async function downloadXlsx(path: string, filename: string): Promise<void> {
  const response = await globalThis.fetch(`${window.location.origin}/api/v1${path}`, {
    method: 'GET',
    credentials: 'include',
  });
  if (!response.ok) {
    const problem = (await response.json().catch(() => undefined)) as Problem | undefined;
    fail(response, problem);
  }
  const blob = await response.blob();
  if (typeof URL.createObjectURL !== 'function') {
    return;
  }
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.click();
  URL.revokeObjectURL(url);
}

export function useAuditLogs(
  filters: AuditLogFilters,
  enabled = true,
): UseQueryResult<AuditLogPageResponse> {
  return useQuery({
    queryKey: reportingKeys.auditLogs(filters),
    enabled,
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/audit-logs', {
        params: { query: filters },
      });
      if (!response.ok || !data) {
        fail(response, error);
      }
      return data;
    },
  });
}

export function useExportAuditLogs(): UseMutationResult<void, Error, AuditLogFilters> {
  return useMutation({
    mutationFn: async (filters: AuditLogFilters) => {
      const qs = buildSearchParams({
        companyId: filters.companyId,
        actorId: filters.actorId,
        systemOnly: filters.systemOnly ? true : undefined,
        entityType: filters.entityType,
        entityId: filters.entityId,
        employeeId: filters.employeeId,
        action: filters.action,
        from: filters.from,
        to: filters.to,
      });
      await downloadXlsx(`/audit-logs/export${qs}`, 'nhat-ky-truy-cap.xlsx');
    },
  });
}

export function useHeadcountReport(
  month: string,
  companyId: string | undefined,
  enabled = true,
): UseQueryResult<HeadcountReportResponse> {
  return useQuery({
    queryKey: reportingKeys.headcount(month, companyId),
    enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/reports/headcount', {
        params: { query: { month, companyId } },
      });
      if (!response.ok || !data) {
        fail(response, error);
      }
      return data;
    },
  });
}

export function useCompanyUnitHeadcount(
  companyId: string,
  month: string,
  enabled = true,
): UseQueryResult<UnitHeadcountItem[]> {
  return useQuery({
    queryKey: reportingKeys.headcountUnits(companyId, month),
    enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/reports/headcount/companies/{companyId}/units',
        {
          params: { path: { companyId }, query: { month } },
        },
      );
      if (!response.ok || !data) {
        fail(response, error);
      }
      return data;
    },
  });
}

export function useExportHeadcountReport(): UseMutationResult<
  void,
  Error,
  { month: string; companyId?: string }
> {
  return useMutation({
    mutationFn: async ({ month, companyId }) => {
      const qs = buildSearchParams({ month, companyId });
      await downloadXlsx(`/reports/headcount/export${qs}`, `bao-cao-nhan-su-${month}.xlsx`);
    },
  });
}

export function useHrDashboard(
  filters: HrDashboardFilters,
  enabled = true,
): UseQueryResult<HrDashboardResponse> {
  return useQuery({
    queryKey: reportingKeys.dashboard(filters),
    enabled,
    staleTime: 60_000,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/reports/dashboard', {
        params: {
          query: {
            month: filters.month,
            companyId: filters.companyId,
            unitId: filters.unitId,
          },
        },
      });
      if (!response.ok || !data) {
        fail(response, error);
      }
      return data;
    },
  });
}
