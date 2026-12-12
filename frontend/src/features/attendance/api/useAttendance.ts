import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type Shift = components['schemas']['Shift'];
export type ShiftRequest = components['schemas']['ShiftRequest'];
export type Holiday = components['schemas']['Holiday'];
export type HolidayRequest = components['schemas']['HolidayRequest'];
export type WorkSchedule = components['schemas']['WorkSchedule'];
export type ShiftAssignment = components['schemas']['ShiftAssignment'];
export type ShiftAssignmentRequest = components['schemas']['ShiftAssignmentRequest'];
export type ShiftAssignmentPage = components['schemas']['ShiftAssignmentPage'];
type Problem = components['schemas']['Problem'];

export const attendanceKeys = { all: ['attendance'] as const };

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

function check(response: Response, error: Problem | undefined): void {
  if (!response.ok) {
    fail(response, error);
  }
}

/** Runs a change, then reloads every attendance query (also after an error: the list may have moved on). */
function useChange<V>(run: (variables: V) => Promise<void>): UseMutationResult<void, Error, V> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (variables: V) => {
      await ensureCsrf();
      await run(variables);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: attendanceKeys.all }),
  });
}

/** Work shifts of a company (US-19). */
export function useShifts(companyId: string | undefined): UseQueryResult<Shift[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'shifts', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/shifts', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export interface ShiftChange {
  companyId: string;
  id?: string;
  body: ShiftRequest;
}

/** Creates a shift, or updates it when `id` is given. */
export function useSaveShift(): UseMutationResult<void, Error, ShiftChange> {
  return useChange(async ({ companyId, id, body }: ShiftChange) => {
    if (id === undefined) {
      const { error, response } = await api.POST('/companies/{companyId}/shifts', {
        params: { path: { companyId } },
        body,
      });
      check(response, error);
      return;
    }
    const { error, response } = await api.PUT('/shifts/{id}', {
      params: { path: { id } },
      body,
    });
    check(response, error);
  });
}

export function useDeleteShift(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/shifts/{id}', { params: { path: { id } } });
    check(response, error);
  });
}

/** Weekly days off and the standard workdays of one month (BR-15). */
export function useWorkSchedule(
  companyId: string | undefined,
  year: number,
  month: number,
): UseQueryResult<WorkSchedule> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'schedule', companyId, year, month],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/work-schedule', {
        params: { path: { companyId: companyId ?? '' }, query: { year, month } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useUpdateWeeklyDaysOff(
  companyId: string | undefined,
): UseMutationResult<void, Error, number[]> {
  return useChange(async (weeklyDaysOff: number[]) => {
    const { error, response } = await api.PUT('/companies/{companyId}/work-schedule', {
      params: { path: { companyId: companyId ?? '' } },
      body: { weeklyDaysOff },
    });
    check(response, error);
  });
}

/** Holidays of a company in one year. */
export function useHolidays(
  companyId: string | undefined,
  year: number,
): UseQueryResult<Holiday[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'holidays', companyId, year],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/holidays', {
        params: { path: { companyId: companyId ?? '' }, query: { year } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAddHoliday(
  companyId: string | undefined,
): UseMutationResult<void, Error, HolidayRequest> {
  return useChange(async (body: HolidayRequest) => {
    const { error, response } = await api.POST('/companies/{companyId}/holidays', {
      params: { path: { companyId: companyId ?? '' } },
      body,
    });
    check(response, error);
  });
}

export function useDeleteHoliday(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/holidays/{id}', { params: { path: { id } } });
    check(response, error);
  });
}

/** Shift assignments of a company, newest first. */
export function useShiftAssignments(
  companyId: string | undefined,
  page: number,
): UseQueryResult<ShiftAssignmentPage> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'assignments', companyId, page],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/shift-assignments', {
        params: { path: { companyId: companyId ?? '' }, query: { page, size: 20 } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAddAssignment(
  companyId: string | undefined,
): UseMutationResult<void, Error, ShiftAssignmentRequest> {
  return useChange(async (body: ShiftAssignmentRequest) => {
    const { error, response } = await api.POST('/companies/{companyId}/shift-assignments', {
      params: { path: { companyId: companyId ?? '' } },
      body,
    });
    check(response, error);
  });
}

export function useDeleteAssignment(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/shift-assignments/{id}', {
      params: { path: { id } },
    });
    check(response, error);
  });
}
