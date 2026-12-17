import { useQuery, type UseQueryResult } from '@tanstack/react-query';
import { api, ApiError } from '../../../shared/api/client';
import { REFERENCE_STALE_TIME } from '../../../shared/api/queryDefaults';
import type { components } from '../../../shared/api/schema';

export type Company = components['schemas']['Company'];
type Problem = components['schemas']['Problem'];

/** Cache key of the company list; the organization feature reloads it after a change. */
export const companiesKey = ['organization', 'companies'] as const;

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** The companies the caller sees (RLS), by name. Lives here so the header can use it without the pages. */
export function useCompanies(): UseQueryResult<Company[]> {
  return useQuery({
    queryKey: companiesKey,
    staleTime: REFERENCE_STALE_TIME,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies');
      return data ?? fail(response, error);
    },
  });
}
