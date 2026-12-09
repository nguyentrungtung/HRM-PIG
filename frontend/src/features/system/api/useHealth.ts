import { useQuery, type UseQueryResult } from '@tanstack/react-query';
import { api } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

type Health = components['schemas']['Health'];

export const systemKeys = {
  all: ['system'] as const,
  health: () => [...systemKeys.all, 'health'] as const,
};

/** Backend liveness (`GET /api/v1/health`). */
export function useHealth(): UseQueryResult<Health> {
  return useQuery({
    queryKey: systemKeys.health(),
    queryFn: async () => {
      const { data, response } = await api.GET('/health');
      if (!response.ok || !data) {
        throw new Error(`Health check failed: HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}
