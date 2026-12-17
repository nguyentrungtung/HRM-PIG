import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { ApiError, api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { useMe } from '../../identity';

export type EmployeeSalary = components['schemas']['EmployeeSalaryResponse'];
export type EmployeeSalaryOverview = components['schemas']['EmployeeSalaryOverviewResponse'];
export type EmployeeSalaryRequest = components['schemas']['EmployeeSalaryRequest'];

type Problem = components['schemas']['Problem'];

export const salaryKeys = {
  byEmployee: (
    accountId: string | undefined,
    companyId: string | undefined,
    employeeId: string | undefined,
  ) => ['payroll', accountId, 'employeeSalary', companyId, employeeId] as const,
  overview: (
    accountId: string | undefined,
    companyId: string | undefined,
    employeeId: string | undefined,
    asOf?: string,
  ) => ['payroll', accountId, 'employeeSalary', companyId, employeeId, asOf ?? 'today'] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Loads effective-dated salary overview & history; disabled unless caller has SENSITIVE:VIEW. */
export function useEmployeeSalaries(
  companyId: string | undefined,
  employeeId: string | undefined,
  asOf?: string,
  enabled = true,
): UseQueryResult<EmployeeSalaryOverview> {
  const accountId = useMe().data?.id;
  return useQuery({
    queryKey: salaryKeys.overview(accountId, companyId, employeeId, asOf),
    enabled: Boolean(companyId) && Boolean(employeeId) && Boolean(accountId) && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/employees/{employeeId}/salaries',
        {
          params: {
            path: { companyId: companyId ?? '', employeeId: employeeId ?? '' },
            query: asOf ? { asOf } : undefined,
          },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useCreateEmployeeSalary(
  companyId: string,
  employeeId: string,
): UseMutationResult<EmployeeSalary, Error, EmployeeSalaryRequest> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/employees/{employeeId}/salaries',
        { params: { path: { companyId, employeeId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({
        queryKey: salaryKeys.byEmployee(accountId, companyId, employeeId),
      });
    },
  });
}

export function useUpdateEmployeeSalary(
  companyId: string,
  employeeId: string,
): UseMutationResult<EmployeeSalary, Error, { salaryId: string; body: EmployeeSalaryRequest }> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
  return useMutation({
    mutationFn: async ({ salaryId, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT(
        '/companies/{companyId}/employees/{employeeId}/salaries/{salaryId}',
        { params: { path: { companyId, employeeId, salaryId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSuccess: () => {
      void qc.invalidateQueries({
        queryKey: salaryKeys.byEmployee(accountId, companyId, employeeId),
      });
    },
  });
}

export function useDeleteEmployeeSalary(
  companyId: string,
  employeeId: string,
): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  const accountId = useMe().data?.id;
  return useMutation({
    mutationFn: async (salaryId) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE(
        '/companies/{companyId}/employees/{employeeId}/salaries/{salaryId}',
        { params: { path: { companyId, employeeId, salaryId } } },
      );
      if (error || response.status >= 400) {
        fail(response, error);
      }
    },
    onSuccess: () => {
      void qc.invalidateQueries({
        queryKey: salaryKeys.byEmployee(accountId, companyId, employeeId),
      });
    },
  });
}
