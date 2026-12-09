import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type CurrentAccount = components['schemas']['CurrentAccount'];
type LoginRequest = components['schemas']['LoginRequest'];

export const identityKeys = {
  all: ['identity'] as const,
  me: () => [...identityKeys.all, 'me'] as const,
};

/** Login failure carrying the backend error code (`IDENTITY_BAD_CREDENTIALS`, …). */
export class LoginError extends Error {
  constructor(readonly code: string | undefined) {
    super(code ?? 'LOGIN_FAILED');
  }
}

/** Makes sure the XSRF-TOKEN cookie exists before a state-changing call (ADR-0013). */
async function ensureCsrf(): Promise<void> {
  await api.GET('/auth/csrf');
}

/** Current account, or `null` when there is no session (401). */
export function useMe(): UseQueryResult<CurrentAccount | null> {
  return useQuery({
    queryKey: identityKeys.me(),
    queryFn: async () => {
      const { data, response } = await api.GET('/auth/me');
      if (response.status === 401) {
        return null;
      }
      if (!response.ok || !data) {
        throw new Error(`Cannot load account: HTTP ${String(response.status)}`);
      }
      return data;
    },
  });
}

export function useLogin(): UseMutationResult<void, LoginError, LoginRequest> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: LoginRequest) => {
      await ensureCsrf();
      const { error, response } = await api.POST('/auth/login', { body });
      if (!response.ok) {
        throw new LoginError(error?.code);
      }
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: identityKeys.me() }),
  });
}

export function useLogout(): UseMutationResult<void, Error, void> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async () => {
      await ensureCsrf();
      await api.POST('/auth/logout');
    },
    onSettled: () => {
      queryClient.clear();
      queryClient.setQueryData(identityKeys.me(), null);
    },
  });
}
