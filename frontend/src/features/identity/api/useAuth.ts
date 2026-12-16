import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type CurrentAccount = Omit<components['schemas']['CurrentAccount'], 'permissions'>;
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

/** Loads the current account, or `null` when there is no session (401). */
async function loadMe(): Promise<CurrentAccount | null> {
  const { data, response } = await api.GET('/auth/me');
  if (response.status === 401) {
    return null;
  }
  if (!response.ok || !data) {
    throw new Error(`Cannot load account: HTTP ${String(response.status)}`);
  }
  return data;
}

/** Current account, or `null` when there is no session (401). */
export function useMe(): UseQueryResult<CurrentAccount | null> {
  return useQuery({ queryKey: identityKeys.me(), queryFn: loadMe });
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
      await queryClient.cancelQueries();
      queryClient.clear();
      // load the account before the login counts as done: the cache may still say "no account" (a 401 or a logout),
      // and nothing on the login page watches it, so an invalidation alone would not reload it before the app opens.
      // No account even now (the browser dropped the session cookie) or no answer → a failed login, not a silent
      // bounce back to this page (TASK-056)
      const me = await queryClient
        .query({ queryKey: identityKeys.me(), queryFn: loadMe, staleTime: 0, retry: false })
        .catch(() => null);
      if (!me) {
        throw new LoginError(undefined);
      }
    },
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
 * Whether the account may use a feature action (`USERS:VIEW`, …) in the company: rights never cross companies,
 * so the UI asks about the working company (TASK-057). The system administrator may do everything. Hides UI
 * only — the backend always enforces (frontend.md §1).
 */
export function can(
  me: CurrentAccount | null | undefined,
  companyId: string | undefined,
  authority: string,
): boolean {
  if (!me) {
    return false;
  }
  if (me.systemAdmin) {
    return !authority.startsWith('PRIVACY:');
  }
  const held = me.companies.find((company) => company.companyId === companyId);
  return held?.permissions.includes(authority) ?? false;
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
