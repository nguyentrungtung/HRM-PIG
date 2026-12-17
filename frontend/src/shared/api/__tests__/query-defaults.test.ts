import { describe, expect, it } from 'vitest';
import { ApiError } from '../client';
import {
  createAppQueryClient,
  DEFAULT_GC_TIME,
  DEFAULT_STALE_TIME,
  REFERENCE_STALE_TIME,
  shouldRetryQuery,
} from '../queryDefaults';

describe('queryDefaults', () => {
  it('configures default staleTime, gcTime and disables window focus refetch', () => {
    const client = createAppQueryClient();
    const queries = client.getDefaultOptions().queries;

    expect(DEFAULT_STALE_TIME).toBe(30_000);
    expect(DEFAULT_GC_TIME).toBe(5 * 60_000);
    expect(REFERENCE_STALE_TIME).toBe(5 * 60_000);
    expect(queries?.staleTime).toBe(30_000);
    expect(queries?.gcTime).toBe(5 * 60_000);
    expect(queries?.refetchOnWindowFocus).toBe(false);
    expect(queries?.retry).toBe(shouldRetryQuery);
  });

  it('never retries 4xx ApiError responses', () => {
    for (const status of [400, 401, 403, 404, 409, 422, 499]) {
      expect(shouldRetryQuery(0, new ApiError(status, `HTTP_${String(status)}`))).toBe(false);
    }
  });

  it('retries transient 5xx and network errors at most once', () => {
    const serverError = new ApiError(503, 'INTERNAL_ERROR');
    const networkError = new TypeError('Failed to fetch');

    expect(shouldRetryQuery(0, serverError)).toBe(true);
    expect(shouldRetryQuery(1, serverError)).toBe(false);
    expect(shouldRetryQuery(0, networkError)).toBe(true);
    expect(shouldRetryQuery(1, networkError)).toBe(false);
    expect(shouldRetryQuery(0, new ApiError(399, 'REDIRECT'))).toBe(true);
  });
});
