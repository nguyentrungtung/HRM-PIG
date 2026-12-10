import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type CurrentAccount = components['schemas']['CurrentAccount'];
type LoginRequest = components['schemas']['LoginRequest'];
type ActivateRequest = components['schemas']['ActivateRequest'];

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

/**
 * Whether the account may use a feature action (`USERS:VIEW`, …): the system administrator may do
 * everything. Hides UI only — the backend always enforces (frontend.md §1).
 */
export function can(me: CurrentAccount | null | undefined, authority: string): boolean {
  return me ? me.systemAdmin || me.permissions.includes(authority) : false;
}

/** Accepts an invitation: sets the password of the account (US-09 AC1). */
export function useActivate(): UseMutationResult<void, LoginError, ActivateRequest> {
  return useMutation({
    mutationFn: async (body: ActivateRequest) => {
      await ensureCsrf();
      const { error, response } = await api.POST('/auth/activate', { body });
      if (!response.ok) {
        throw new LoginError(error?.code);
      }
    },
  });
}
