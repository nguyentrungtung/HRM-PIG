import {
  queryOptions,
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import { REFERENCE_STALE_TIME } from '../../../shared/api/queryDefaults';
import type { components } from '../../../shared/api/schema';
import { companiesKey, type Company } from '../../workspace';

export { useCompanies, type Company } from '../../workspace';

export type CompanyRequest = components['schemas']['CompanyRequest'];
export type Unit = components['schemas']['Unit'];
export type UnitRequest = components['schemas']['UnitRequest'];
export type UnitType = components['schemas']['UnitType'];
type Problem = components['schemas']['Problem'];

export const organizationKeys = {
  all: ['organization'] as const,
  companies: (): typeof companiesKey => companiesKey,
  units: (companyId: string) => [...organizationKeys.all, 'units', companyId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/**
 * Create or update a company. Errors are {@link ApiError} for HTTP failures and plain `Error`s for
 * network failures; the list is reloaded either way, so a 409 shows the other editor's data.
 */
export function useSaveCompany(): UseMutationResult<
  Company,
  Error,
  { id?: string; body: CompanyRequest }
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = id
        ? await api.PUT('/companies/{id}', { params: { path: { id } }, body })
        : await api.POST('/companies', { body });
      return data ?? fail(response, error);
    },
    // success waits for the fresh list; a failure is shown at once and the list reloads behind it
    onSuccess: () => queryClient.invalidateQueries({ queryKey: organizationKeys.companies() }),
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: organizationKeys.companies() });
    },
  });
}

export function unitsQueryOptions(
  companyId: string | undefined,
): ReturnType<
  typeof queryOptions<Unit[], Error, Unit[], ReturnType<typeof organizationKeys.units>>
> {
  return queryOptions({
    queryKey: organizationKeys.units(companyId ?? ''),
    enabled: companyId !== undefined,
    staleTime: REFERENCE_STALE_TIME,
    queryFn: async (): Promise<Unit[]> => {
      const { data, error, response } = await api.GET('/companies/{companyId}/units', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useUnits(companyId: string | undefined): UseQueryResult<Unit[]> {
  return useQuery(unitsQueryOptions(companyId));
}

export type UnitChange =
  | { kind: 'create'; body: UnitRequest }
  | { kind: 'update'; id: string; body: UnitRequest }
  | { kind: 'move'; id: string; parentId: string | null }
  | { kind: 'delete'; id: string };

/** Every change of the unit tree of one company; refreshes the tree afterwards, also after errors. */
export function useChangeUnit(companyId: string): UseMutationResult<void, Error, UnitChange> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (change) => {
      await ensureCsrf();
      const result = await send(companyId, change);
      if (!result.response.ok) {
        fail(result.response, result.error);
      }
    },
    // success waits for the fresh list; a failure is shown at once and the list reloads behind it
    onSuccess: () => queryClient.invalidateQueries({ queryKey: organizationKeys.units(companyId) }),
    onError: () => {
      void queryClient.invalidateQueries({ queryKey: organizationKeys.units(companyId) });
    },
  });
}

async function send(
  companyId: string,
  change: UnitChange,
): Promise<{ response: Response; error?: Problem }> {
  switch (change.kind) {
    case 'create':
      return api.POST('/companies/{companyId}/units', {
        params: { path: { companyId } },
        body: change.body,
      });
    case 'update':
      return api.PUT('/units/{id}', { params: { path: { id: change.id } }, body: change.body });
    case 'move':
      return api.POST('/units/{id}/move', {
        params: { path: { id: change.id } },
        body: { parentId: change.parentId },
      });
    case 'delete':
      return api.DELETE('/units/{id}', { params: { path: { id: change.id } } });
  }
}
