import { useQuery, type UseQueryResult } from '@tanstack/react-query';
import { api, ApiError } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type DirectoryEntry = components['schemas']['DirectoryEntry'];
export type DirectoryConcurrentPost = components['schemas']['DirectoryConcurrentPost'];
export type DirectoryPageResponse = components['schemas']['DirectoryPage'];

export interface DirectoryQueryParams {
  q?: string;
  companyId?: string;
  unitId?: string;
  includeSubunits?: boolean;
  page?: number;
  size?: number;
}

export const directoryKeys = {
  all: ['directory'] as const,
  list: (params: DirectoryQueryParams) => [...directoryKeys.all, params] as const,
};

function fail(response: Response, error: components['schemas']['Problem'] | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Searches active employees across the group without exposing sensitive fields. */
export function useDirectory(
  params: DirectoryQueryParams,
  enabled = true,
): UseQueryResult<DirectoryPageResponse> {
  return useQuery({
    queryKey: directoryKeys.list(params),
    enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/directory', {
        params: {
          query: {
            ...(params.q ? { q: params.q } : {}),
            ...(params.companyId ? { companyId: params.companyId } : {}),
            ...(params.unitId ? { unitId: params.unitId } : {}),
            ...(params.includeSubunits !== undefined
              ? { includeSubunits: params.includeSubunits }
              : {}),
            page: params.page ?? 0,
            size: params.size ?? 20,
          },
        },
      });
      return data ?? fail(response, error);
    },
  });
}
