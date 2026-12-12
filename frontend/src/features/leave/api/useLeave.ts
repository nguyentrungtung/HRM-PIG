import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type LeavePolicy = components['schemas']['LeavePolicy'];
export type LeavePolicyRequest = components['schemas']['LeavePolicyRequest'];
export type LeaveBalance = components['schemas']['LeaveBalance'];
export type LeaveBalancePage = components['schemas']['LeaveBalancePage'];
export type LeaveAdjustment = components['schemas']['LeaveAdjustment'];
export type LeaveAdjustmentRequest = components['schemas']['LeaveAdjustmentRequest'];
type Problem = components['schemas']['Problem'];

export const leaveKeys = { all: ['leave'] as const };

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

/** The leave policy of a company (US-18). */
export function useLeavePolicy(companyId: string | undefined): UseQueryResult<LeavePolicy> {
  return useQuery({
    queryKey: [...leaveKeys.all, 'policy', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/leave-policy', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Saves the policy; the page reloads it and the balances afterwards, also after errors. */
export function useUpdateLeavePolicy(
  companyId: string | undefined,
): UseMutationResult<LeavePolicy, Error, LeavePolicyRequest> {
  const queryClient = useQueryClient();
  const refresh = (): Promise<void> => queryClient.invalidateQueries({ queryKey: leaveKeys.all });
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/companies/{companyId}/leave-policy', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: refresh,
    onError: () => {
      void refresh();
    },
  });
}

/** Leave balances the caller may see, one page. */
export function useLeaveBalances(
  companyId: string | undefined,
  year: number,
  q: string,
  page: number,
): UseQueryResult<LeaveBalancePage> {
  return useQuery({
    queryKey: [...leaveKeys.all, 'balances', companyId, year, q, page],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/leave-balances', {
        params: {
          path: { companyId: companyId ?? '' },
          query: { year, q: q === '' ? undefined : q, page, size: 20 },
        },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Manual adjustments of one employee in a year, newest first. */
export function useLeaveAdjustments(
  companyId: string | undefined,
  employeeId: string | undefined,
  year: number,
): UseQueryResult<LeaveAdjustment[]> {
  return useQuery({
    queryKey: [...leaveKeys.all, 'adjustments', companyId, employeeId, year],
    enabled: companyId !== undefined && employeeId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/leave-balances/{employeeId}/adjustments',
        {
          params: {
            path: { companyId: companyId ?? '', employeeId: employeeId ?? '' },
            query: { year },
          },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export interface AdjustLeave {
  employeeId: string;
  body: LeaveAdjustmentRequest;
}

/** Records a manual adjustment with its mandatory reason (AC6). */
export function useAdjustLeave(
  companyId: string | undefined,
): UseMutationResult<LeaveBalance, Error, AdjustLeave> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async ({ employeeId, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/leave-balances/{employeeId}/adjustments',
        { params: { path: { companyId: companyId ?? '', employeeId } }, body },
      );
      return data ?? fail(response, error);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: leaveKeys.all }),
  });
}
