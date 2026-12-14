import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { employeeKeys } from './useEmployees';

export type WorkAssignment = components['schemas']['WorkAssignment'];
export type AssignmentStatus = components['schemas']['AssignmentStatus'];
export type TransferRequest = components['schemas']['TransferRequest'];
export type ConcurrentPostRequest = components['schemas']['ConcurrentPostRequest'];
export type AssignmentEndRequest = components['schemas']['AssignmentEndRequest'];
type Problem = components['schemas']['Problem'];

export const assignmentKeys = {
  all: ['assignments'] as const,
  ofEmployee: (employeeId: string) => ['assignments', 'employee', employeeId] as const,
  mine: () => ['assignments', 'mine'] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Work history of one employee, oldest first (FR-05); `mine` reads the caller's own (FR-06). */
export function useAssignments(employeeId: string, mine = false): UseQueryResult<WorkAssignment[]> {
  return useQuery({
    queryKey: mine ? assignmentKeys.mine() : assignmentKeys.ofEmployee(employeeId),
    queryFn: async () => {
      const { data, error, response } = mine
        ? await api.GET('/employees/me/assignments')
        : await api.GET('/employees/{employeeId}/assignments', {
            params: { path: { employeeId } },
          });
      return data ?? fail(response, error);
    },
  });
}

/** History and record change together: a transfer may move the record at once. */
function useRefresh(): () => Promise<void> {
  const qc = useQueryClient();
  return async () => {
    await Promise.all([
      qc.invalidateQueries({ queryKey: assignmentKeys.all }),
      qc.invalidateQueries({ queryKey: employeeKeys.all }),
    ]);
  };
}

/** Transfers an employee inside the company. */
export function useTransfer(
  employeeId: string,
): UseMutationResult<WorkAssignment, Error, TransferRequest> {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/employees/{employeeId}/transfers', {
        params: { path: { employeeId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: refresh,
  });
}

/** Records a concurrent post. */
export function useAddConcurrentPost(
  employeeId: string,
): UseMutationResult<WorkAssignment, Error, ConcurrentPostRequest> {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/employees/{employeeId}/concurrent-posts', {
        params: { path: { employeeId } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: refresh,
  });
}

/** Sets the last day of a concurrent post. */
export function useEndConcurrentPost(): UseMutationResult<
  WorkAssignment,
  Error,
  { id: string; body: AssignmentEndRequest }
> {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/assignments/{id}', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: refresh,
  });
}

/** Cancels a transfer or post that has not started. */
export function useCancelAssignment(): UseMutationResult<void, Error, string> {
  const refresh = useRefresh();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/assignments/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: refresh,
  });
}
