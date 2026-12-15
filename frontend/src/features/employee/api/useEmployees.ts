import {
  keepPreviousData,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type Employee = components['schemas']['Employee'];
export type EmployeeRequest = components['schemas']['EmployeeRequest'];
export type EmployeeListItem = components['schemas']['EmployeeListItem'];
export type EmployeePage = components['schemas']['EmployeePage'];
export type EmployeeSaved = components['schemas']['EmployeeSaved'];
export type EmployeeStatus = components['schemas']['EmployeeStatus'];
export type Gender = components['schemas']['Gender'];
type Problem = components['schemas']['Problem'];

export const GENDERS: readonly Gender[] = ['MALE', 'FEMALE', 'OTHER'];
export const STATUSES: readonly EmployeeStatus[] = ['ACTIVE', 'TERMINATED'];
export const PAGE_SIZE = 20;

/** Filters and page of the employee list (server-side, frontend.md §3). */
export interface EmployeeQuery {
  companyId?: string;
  unitId?: string;
  status?: EmployeeStatus;
  q?: string;
  page: number;
  size: number;
}

export const employeeKeys = {
  all: ['employee'] as const,
  list: (query: EmployeeQuery) => [...employeeKeys.all, 'list', query] as const,
  detail: (id: string) => [...employeeKeys.all, 'detail', id] as const,
  me: () => [...employeeKeys.all, 'me'] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useEmployees(query: EmployeeQuery): UseQueryResult<EmployeePage> {
  return useQuery({
    queryKey: employeeKeys.list(query),
    // the list belongs to the working company (TASK-057): wait until it is known
    enabled: query.companyId !== undefined,
    placeholderData: keepPreviousData,
    queryFn: async () => {
      const q = query.q?.trim();
      const { data, error, response } = await api.GET('/employees', {
        params: { query: { ...query, q: q === '' ? undefined : q } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Each fetch of a record is a logged view: no background refetch, reuse for a few minutes. */
const LOGGED_VIEW = { refetchOnWindowFocus: false, staleTime: 5 * 60_000 } as const;

/** One record; opening it with sensitive rights is logged on the server (BR-20). */
export function useEmployee(id: string | undefined): UseQueryResult<Employee> {
  return useQuery({
    queryKey: employeeKeys.detail(id ?? ''),
    enabled: id !== undefined,
    ...LOGGED_VIEW,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** The caller's own record (US-05). */
export function useMyEmployee(): UseQueryResult<Employee> {
  return useQuery({
    queryKey: employeeKeys.me(),
    retry: false,
    ...LOGGED_VIEW,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees/me');
      return data ?? fail(response, error);
    },
  });
}

export type EmployeeChange =
  { kind: 'create'; body: EmployeeRequest } | { kind: 'update'; id: string; body: EmployeeRequest };

/** Create or update a record; every employee query reloads afterwards. */
export function useSaveEmployee(): UseMutationResult<EmployeeSaved, Error, EmployeeChange> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (change) => {
      await ensureCsrf();
      const { data, error, response } =
        change.kind === 'create'
          ? await api.POST('/employees', { body: change.body })
          : await api.PUT('/employees/{id}', {
              params: { path: { id: change.id } },
              body: change.body,
            });
      return data ?? fail(response, error);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: employeeKeys.all }),
  });
}

export type LeavingRequest = components['schemas']['LeavingRequest'];

/** Record or move the last working day (PUT), or cancel it (`body` null, DELETE) — BR-41, TASK-023. */
export function useLeaving(): UseMutationResult<
  void,
  Error,
  { id: string; body: LeavingRequest | null }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { error, response } = body
        ? await api.PUT('/employees/{id}/leaving', { params: { path: { id } }, body })
        : await api.DELETE('/employees/{id}/leaving', { params: { path: { id } } });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: employeeKeys.all }),
  });
}
