import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type Contract = components['schemas']['Contract'];
export type ContractRequest = components['schemas']['ContractRequest'];
export type ContractType = components['schemas']['ContractType'];
export type ContractStatus = components['schemas']['ContractStatus'];
export type TerminationRequest = components['schemas']['TerminationRequest'];
export type ExpiringContract = components['schemas']['ExpiringContract'];
type Problem = components['schemas']['Problem'];

export const CONTRACT_TYPES: readonly ContractType[] = ['PROBATION', 'FIXED_TERM', 'INDEFINITE'];

export const contractKeys = {
  all: ['contracts'] as const,
  ofEmployee: (employeeId: string) => ['contracts', 'employee', employeeId] as const,
  mine: () => ['contracts', 'mine'] as const,
  expiring: (companyId: string | undefined, days: number) =>
    ['contracts', 'expiring', companyId, days] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Contracts of one employee, oldest first (US-07); `mine` reads the caller's own (FR-06). */
export function useContracts(employeeId: string, mine = false): UseQueryResult<Contract[]> {
  return useQuery({
    queryKey: mine ? contractKeys.mine() : contractKeys.ofEmployee(employeeId),
    queryFn: async () => {
      const { data, error, response } = mine
        ? await api.GET('/employees/me/contracts')
        : await api.GET('/employees/{employeeId}/contracts', {
            params: { path: { employeeId } },
          });
      return data ?? fail(response, error);
    },
  });
}

/** Adds (no id) or changes (with id) a contract. */
export function useSaveContract(
  employeeId: string,
): UseMutationResult<Contract, Error, { id?: string; body: ContractRequest }> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/contracts/{id}', { params: { path: { id } }, body })
        : await api.POST('/employees/{employeeId}/contracts', {
            params: { path: { employeeId } },
            body,
          });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: contractKeys.all }),
  });
}

/** Ends a contract early. */
export function useTerminateContract(): UseMutationResult<
  Contract,
  Error,
  { id: string; body: TerminationRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/contracts/{id}/termination', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: contractKeys.all }),
  });
}

/** Running contracts of a company ending within `days`. */
export function useExpiringContracts(
  companyId: string | undefined,
  days: number,
): UseQueryResult<ExpiringContract[]> {
  return useQuery({
    queryKey: contractKeys.expiring(companyId, days),
    enabled: Boolean(companyId),
    queryFn: async () => {
      const { data, error, response } = await api.GET('/contracts/expiring', {
        params: { query: { companyId: companyId ?? '', days } },
      });
      return data ?? fail(response, error);
    },
  });
}
