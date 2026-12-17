import { api, ApiError } from './client';
import type { components } from './schema';

export type EmployeeListItem = components['schemas']['EmployeeListItem'];
export type EmployeePage = components['schemas']['EmployeePage'];
export type EmployeeStatus = components['schemas']['EmployeeStatus'];
type Problem = components['schemas']['Problem'];

/** Base query key shared by employee list and picker queries so employee mutations invalidate both. */
export const employeeBaseKey = ['employee'] as const;

/** Query parameters for the server-paginated employee directory/picker endpoint (`GET /employees`). */
export interface EmployeePageQuery {
  companyId?: string;
  unitId?: string;
  status?: EmployeeStatus;
  q?: string;
  page: number;
  size: number;
}

/** Fetches one page of employees, trimming the search string and throwing {@link ApiError} on failure. */
export async function fetchEmployeesPage(query: EmployeePageQuery): Promise<EmployeePage> {
  const q = query.q?.trim();
  const { data, error, response } = await api.GET('/employees', {
    params: { query: { ...query, q: q === '' ? undefined : q } },
  });
  if (!data) {
    const { code, ...properties } = (error as Problem | undefined) ?? {};
    throw new ApiError(response.status, code, properties);
  }
  return data;
}
