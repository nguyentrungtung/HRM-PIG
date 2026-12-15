import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { identityKeys } from './useAuth';

export type Session = components['schemas']['Session'];
type ChangePasswordRequest = components['schemas']['ChangePasswordRequest'];

/** A refused change with the backend code (`IDENTITY_WEAK_PASSWORD`, …) and its `reason`. */
export class SecurityError extends Error {
  constructor(
    readonly code: string | undefined,
    readonly reason?: string,
  ) {
    super(code ?? 'SECURITY_FAILED');
  }
}

const sessionsKey = [...identityKeys.all, 'sessions'] as const;

/** Open sessions of the signed-in account, newest first (BR-40). */
export function useMySessions(): UseQueryResult<Session[]> {
  return useQuery({
    queryKey: sessionsKey,
    queryFn: async () => {
      const { data, response } = await api.GET('/auth/sessions');
      if (!response.ok || !data) {
        throw new SecurityError(undefined);
      }
      return data;
    },
  });
}

/** Changes the password; the other sessions end, so the list reloads (BR-39). */
export function useChangePassword(): UseMutationResult<void, SecurityError, ChangePasswordRequest> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { error, response } = await api.POST('/auth/password', { body });
      if (!response.ok) {
        const problem = error as { code?: string; reason?: string } | undefined;
        throw new SecurityError(problem?.code, problem?.reason);
      }
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: sessionsKey }),
  });
}

/** Logs one of my sessions out; it stops working on its next request (TASK-023 AC4). */
export function useEndSession(): UseMutationResult<void, SecurityError, string> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (handle) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/auth/sessions/{handle}', {
        params: { path: { handle } },
      });
      if (!response.ok) {
        throw new SecurityError(error?.code);
      }
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: sessionsKey }),
  });
}
