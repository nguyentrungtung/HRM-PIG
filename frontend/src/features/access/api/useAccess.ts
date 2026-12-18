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
import { identityKeys } from '../../identity';

export type Role = components['schemas']['Role'];
export type RoleRequest = components['schemas']['RoleRequest'];
export type RoleScope = components['schemas']['RoleScope'];
export type Feature = components['schemas']['Feature'];
export type PermissionAction = components['schemas']['PermissionAction'];
export type Account = components['schemas']['CompanyAccount'];
export type AccountRequest = components['schemas']['CompanyAccountRequest'];
export type AssignmentRequest = components['schemas']['AssignmentRequest'];
type Problem = components['schemas']['Problem'];

export const FEATURES: readonly Feature[] = [
  'ORGANIZATION',
  'EMPLOYEES',
  'REQUESTS',
  'REQUEST_TYPES',
  'ATTENDANCE',
  'TIMESHEETS',
  'PAYROLL',
  'DOCUMENTS',
  'ANNOUNCEMENTS',
  'REPORTS',
  'AUDIT_LOGS',
  'USERS',
  'ASSETS',
  'ADVANCES',
  'CALENDAR',
  'ONBOARDING',
  'CORRESPONDENCE',
  'PRIVACY',
];
export const ACTIONS: readonly PermissionAction[] = [
  'VIEW',
  'CREATE',
  'UPDATE',
  'DELETE',
  'APPROVE',
];
export const SCOPES: readonly RoleScope[] = ['SELF', 'UNIT', 'COMPANY', 'GROUP'];

export const accessKeys = {
  all: ['access'] as const,
  roles: (companyId: string) => [...accessKeys.all, 'roles', companyId] as const,
  accounts: () => [...accessKeys.all, 'accounts'] as const,
  companyAccounts: (companyId: string) => [...accessKeys.accounts(), companyId] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

async function check(result: Promise<{ response: Response; error?: Problem }>): Promise<void> {
  const { response, error } = await result;
  if (!response.ok) {
    fail(response, error);
  }
}

export function rolesQueryOptions(
  companyId: string | undefined,
): ReturnType<typeof queryOptions<Role[], Error, Role[], ReturnType<typeof accessKeys.roles>>> {
  return queryOptions({
    queryKey: accessKeys.roles(companyId ?? ''),
    enabled: companyId !== undefined,
    staleTime: REFERENCE_STALE_TIME,
    queryFn: async (): Promise<Role[]> => {
      const { data, error, response } = await api.GET('/companies/{companyId}/roles', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useRoles(companyId: string | undefined): UseQueryResult<Role[]> {
  return useQuery(rolesQueryOptions(companyId));
}

export type RoleChange =
  | { kind: 'create'; body: RoleRequest }
  | { kind: 'update'; id: string; body: RoleRequest }
  | { kind: 'delete'; id: string };

/** Create, update or delete a role of one company; the list reloads afterwards, also after errors. */
export function useChangeRole(companyId: string): UseMutationResult<void, Error, RoleChange> {
  const queryClient = useQueryClient();
  const refresh = async (): Promise<void> => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: accessKeys.all }),
      queryClient.invalidateQueries({ queryKey: identityKeys.me() }),
    ]);
  };
  return useMutation({
    mutationFn: async (change) => {
      await ensureCsrf();
      switch (change.kind) {
        case 'create':
          return check(
            api.POST('/companies/{companyId}/roles', {
              params: { path: { companyId } },
              body: change.body,
            }),
          );
        case 'update':
          return check(
            api.PUT('/roles/{id}', { params: { path: { id: change.id } }, body: change.body }),
          );
        case 'delete':
          return check(api.DELETE('/roles/{id}', { params: { path: { id: change.id } } }));
      }
    },
    onSuccess: refresh,
    onError: () => {
      void refresh();
    },
  });
}

/** Accounts of the company, each with its one role there (TASK-057). */
export function useAccounts(companyId: string | undefined): UseQueryResult<Account[]> {
  return useQuery({
    queryKey: accessKeys.companyAccounts(companyId ?? ''),
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/accounts', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export type AccountChange =
  | { kind: 'create'; companyId: string; body: AccountRequest }
  | { kind: 'assign'; id: string; companyId: string; body: AssignmentRequest }
  | { kind: 'remove'; id: string; companyId: string }
  | { kind: 'lock' | 'unlock' | 'invite' | 'revoke'; id: string };

/** Every change of an account (US-09); the list reloads afterwards, also after errors. */
export function useChangeAccount(): UseMutationResult<void, Error, AccountChange> {
  const queryClient = useQueryClient();
  const refresh = async (): Promise<void> => {
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: accessKeys.accounts() }),
      queryClient.invalidateQueries({ queryKey: identityKeys.me() }),
    ]);
  };
  return useMutation({
    mutationFn: async (change) => {
      await ensureCsrf();
      return check(sendAccount(change));
    },
    onSuccess: refresh,
    onError: () => {
      void refresh();
    },
  });
}

function sendAccount(change: AccountChange): Promise<{ response: Response; error?: Problem }> {
  switch (change.kind) {
    case 'create':
      return api.POST('/companies/{companyId}/accounts', {
        params: { path: { companyId: change.companyId } },
        body: change.body,
      });
    case 'assign':
      return api.PUT('/accounts/{id}/companies/{companyId}/role', {
        params: { path: { id: change.id, companyId: change.companyId } },
        body: change.body,
      });
    case 'remove':
      return api.DELETE('/accounts/{id}/companies/{companyId}/role', {
        params: { path: { id: change.id, companyId: change.companyId } },
      });
    case 'lock':
      return api.POST('/accounts/{id}/lock', { params: { path: { id: change.id } } });
    case 'unlock':
      return api.POST('/accounts/{id}/unlock', { params: { path: { id: change.id } } });
    case 'invite':
      return api.POST('/accounts/{id}/invitation', { params: { path: { id: change.id } } });
    case 'revoke':
      return api.POST('/accounts/{id}/sessions/revoke', { params: { path: { id: change.id } } });
  }
}
