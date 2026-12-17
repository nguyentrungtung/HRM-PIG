import { QueryClient } from '@tanstack/react-query';
import { ApiError } from './client';

/** Default freshness window for general server queries (TASK-089). */
export const DEFAULT_STALE_TIME = 30_000;

/** Default cache retention window after a query becomes unused. */
export const DEFAULT_GC_TIME = 5 * 60_000;

/** Freshness window for slow-changing reference lists (companies, units, roles, employee pickers). */
export const REFERENCE_STALE_TIME = 5 * 60_000;

/**
 * Retries transient network / 5xx errors once, while failing fast on 4xx client errors (400..499)
 * so validation, auth (401/403), not-found, and conflict responses never trigger wasted loops.
 */
export function shouldRetryQuery(failureCount: number, error: unknown): boolean {
  if (error instanceof ApiError && error.status >= 400 && error.status < 500) {
    return false;
  }
  return failureCount < 1;
}

/** Creates the app's configured TanStack QueryClient with tuned caching and retry defaults. */
export function createAppQueryClient(): QueryClient {
  return new QueryClient({
    defaultOptions: {
      queries: {
        staleTime: DEFAULT_STALE_TIME,
        gcTime: DEFAULT_GC_TIME,
        refetchOnWindowFocus: false,
        retry: shouldRetryQuery,
      },
    },
  });
}
