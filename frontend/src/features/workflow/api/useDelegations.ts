import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type Delegation = components['schemas']['DelegationResponse'];
export type DelegationList = components['schemas']['DelegationListResponse'];
export type CreateDelegationBody = components['schemas']['CreateDelegationRequest'];
export type WorkflowSettings = components['schemas']['WorkflowSettingsResponse'];
type Problem = components['schemas']['Problem'];

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** Outgoing and incoming approval delegations of the caller in `companyId`. */
export function useDelegations(companyId: string | undefined): UseQueryResult<DelegationList> {
  return useQuery({
    queryKey: ['delegations', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/delegations', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Creates an outgoing approval delegation inside `companyId`. */
export function useCreateDelegation(
  companyId: string | undefined,
): UseMutationResult<Delegation, Error, CreateDelegationBody> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/companies/{companyId}/delegations', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['delegations', companyId] }),
  });
}

/** Revokes an active outgoing delegation early. */
export function useRevokeDelegation(
  companyId: string | undefined,
): UseMutationResult<Delegation, Error, string> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/delegations/{id}/revoke', {
        params: { path: { id } },
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['delegations', companyId] }),
  });
}

/** Overdue approval reminder threshold (`approvalReminderHours`) for `companyId`. */
export function useWorkflowSettings(
  companyId: string | undefined,
  enabled = true,
): UseQueryResult<WorkflowSettings> {
  return useQuery({
    queryKey: ['workflow-settings', companyId],
    enabled: companyId !== undefined && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/workflow-settings', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Updates `approvalReminderHours` (1-168) for `companyId`. */
export function useUpdateWorkflowSettings(
  companyId: string | undefined,
): UseMutationResult<WorkflowSettings, Error, number> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (approvalReminderHours) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/companies/{companyId}/workflow-settings', {
        params: { path: { companyId: companyId ?? '' } },
        body: { approvalReminderHours },
      });
      return data ?? fail(response, error);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['workflow-settings', companyId], updated);
    },
  });
}
