import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { attendanceKeys } from './useAttendance';

export type Timesheet = components['schemas']['Timesheet'];
export type TimesheetRow = components['schemas']['TimesheetRow'];
export type TimesheetDay = components['schemas']['TimesheetDay'];
export type TimesheetTotals = components['schemas']['TimesheetTotals'];
export type TimesheetVersion = components['schemas']['TimesheetVersion'];
export type TimesheetDayEditRequest = components['schemas']['TimesheetDayEditRequest'];
export type AttendanceRule = components['schemas']['AttendanceRule'];
export type AttendanceRuleRequest = components['schemas']['AttendanceRuleRequest'];
export type AttendanceSymbol = components['schemas']['AttendanceSymbol'];
export type ReducedHours = components['schemas']['ReducedHours'];
export type ReducedHoursRequest = components['schemas']['ReducedHoursRequest'];
type Problem = components['schemas']['Problem'];

const timesheetKeys = {
  all: [...attendanceKeys.all, 'timesheet'] as const,
  month: (companyId: string | undefined, month: string) =>
    [...attendanceKeys.all, 'timesheet', companyId, month] as const,
};

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

function check(response: Response, error: Problem | undefined): void {
  if (!response.ok) {
    fail(response, error);
  }
}

/** Runs a change, then reloads every attendance query (the timesheet, the rule, the balances). */
function useChange<V, R = void>(run: (variables: V) => Promise<R>): UseMutationResult<R, Error, V> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (variables: V) => {
      await ensureCsrf();
      return run(variables);
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: attendanceKeys.all }),
  });
}

/** True when the month was never computed: the page offers "Tính lại" instead of an error. */
export function isNotComputed(error: Error | null): boolean {
  return error instanceof ApiError && error.code === 'ATT_TIMESHEET_NOT_FOUND';
}

/** The timesheet of a company-month, limited to the caller's data scope (TASK-036 §3 F). */
export function useTimesheet(
  companyId: string | undefined,
  month: string,
): UseQueryResult<Timesheet> {
  return useQuery({
    queryKey: timesheetKeys.month(companyId, month),
    enabled: companyId !== undefined,
    retry: false,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/timesheets/{month}', {
        params: { path: { companyId: companyId ?? '', month } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** The signed-in employee's own line (AC19). */
export function useMyTimesheet(month: string): UseQueryResult<Timesheet> {
  return useQuery({
    queryKey: [...timesheetKeys.all, 'mine', month],
    retry: false,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/attendance/my-timesheets/{month}', {
        params: { path: { month } },
      });
      return data ?? fail(response, error);
    },
  });
}

export interface MonthTarget {
  companyId: string;
  month: string;
}

export function useRecompute(): UseMutationResult<void, Error, MonthTarget> {
  return useChange(async ({ companyId, month }: MonthTarget) => {
    const { error, response } = await api.POST(
      '/companies/{companyId}/timesheets/{month}/recompute',
      { params: { path: { companyId, month } } },
    );
    check(response, error);
  });
}

export interface CloseInput extends MonthTarget {
  force?: boolean;
  reason?: string;
}

/** Closes the month (AC34: 409 with `pendingRequests` while requests wait, unless forced with a reason). */
export function useCloseTimesheet(): UseMutationResult<void, Error, CloseInput> {
  return useChange(async ({ companyId, month, force, reason }: CloseInput) => {
    const { error, response } = await api.POST('/companies/{companyId}/timesheets/{month}/close', {
      params: { path: { companyId, month } },
      body: { force: force ?? false, reason: reason ?? null },
    });
    check(response, error);
  });
}

export interface ReopenInput extends MonthTarget {
  reason: string;
}

export function useReopenTimesheet(): UseMutationResult<void, Error, ReopenInput> {
  return useChange(async ({ companyId, month, reason }: ReopenInput) => {
    const { error, response } = await api.POST('/companies/{companyId}/timesheets/{month}/reopen', {
      params: { path: { companyId, month } },
      body: { reason },
    });
    check(response, error);
  });
}

/** Every closing of the month, newest first (AC32). */
export function useTimesheetVersions(
  companyId: string | undefined,
  month: string,
  enabled: boolean,
): UseQueryResult<TimesheetVersion[]> {
  return useQuery({
    queryKey: [...timesheetKeys.month(companyId, month), 'versions'],
    enabled: enabled && companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/timesheets/{month}/versions',
        { params: { path: { companyId: companyId ?? '', month } } },
      );
      return data ?? fail(response, error);
    },
  });
}

/** One closed version with its sheet. */
export function useTimesheetVersion(
  companyId: string | undefined,
  month: string,
  number: number | undefined,
): UseQueryResult<TimesheetVersion> {
  return useQuery({
    queryKey: [...timesheetKeys.month(companyId, month), 'versions', number],
    enabled: companyId !== undefined && number !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/timesheets/{month}/versions/{number}',
        { params: { path: { companyId: companyId ?? '', month, number: number ?? 0 } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export interface DayTarget extends MonthTarget {
  employeeId: string;
  date: string;
}

/** Sets a day by hand, with a reason (AC17). */
export function useEditDay(): UseMutationResult<
  void,
  Error,
  DayTarget & { body: TimesheetDayEditRequest }
> {
  return useChange(async ({ companyId, month, employeeId, date, body }) => {
    const { error, response } = await api.PUT(
      '/companies/{companyId}/timesheets/{month}/days/{employeeId}/{date}',
      { params: { path: { companyId, month, employeeId, date } }, body },
    );
    check(response, error);
  });
}

/** Drops the hand-set value: the day is computed again. */
export function useClearDay(): UseMutationResult<void, Error, DayTarget> {
  return useChange(async ({ companyId, month, employeeId, date }: DayTarget) => {
    const { error, response } = await api.DELETE(
      '/companies/{companyId}/timesheets/{month}/days/{employeeId}/{date}',
      { params: { path: { companyId, month, employeeId, date } } },
    );
    check(response, error);
  });
}

/** Ticks or unticks "Áp dụng phép" (AC18); 422 `ATT_LEAVE_NOT_ENOUGH` when the balance is short. */
export function useApplyLeave(): UseMutationResult<void, Error, DayTarget & { apply: boolean }> {
  return useChange(async ({ companyId, month, employeeId, date, apply }) => {
    const { error, response } = await api.PUT(
      '/companies/{companyId}/timesheets/{month}/days/{employeeId}/{date}/apply-leave',
      { params: { path: { companyId, month, employeeId, date } }, body: { apply } },
    );
    check(response, error);
  });
}

/** Address of the .xlsx export (AC22): a plain link downloads it with the session cookie. */
export function exportUrl(companyId: string, month: string): string {
  return `/api/v1/companies/${encodeURIComponent(companyId)}/timesheets/${encodeURIComponent(month)}/export`;
}

/** The timesheet rule of a company (TASK-036 §3 B). */
export function useAttendanceRule(companyId: string | undefined): UseQueryResult<AttendanceRule> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'rule', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/attendance-rule', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useSaveAttendanceRule(): UseMutationResult<
  void,
  Error,
  { companyId: string; body: AttendanceRuleRequest }
> {
  return useChange(async ({ companyId, body }) => {
    const { error, response } = await api.PUT('/companies/{companyId}/attendance-rule', {
      params: { path: { companyId } },
      body,
    });
    check(response, error);
  });
}

/** "Tính thử" (AC21): the month under an unsaved rule; nothing is stored. */
export function usePreviewTimesheet(): UseMutationResult<
  Timesheet,
  Error,
  MonthTarget & { body: AttendanceRuleRequest }
> {
  return useMutation({
    mutationFn: async ({ companyId, month, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST(
        '/companies/{companyId}/timesheets/{month}/preview',
        { params: { path: { companyId, month } }, body },
      );
      return data ?? fail(response, error);
    },
  });
}

/** Reduced working time of women employees (Q16). */
export function useReducedHours(companyId: string | undefined): UseQueryResult<ReducedHours[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'reduced-hours', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/reduced-hours', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useAddReducedHours(): UseMutationResult<
  void,
  Error,
  { companyId: string; body: ReducedHoursRequest }
> {
  return useChange(async ({ companyId, body }) => {
    const { error, response } = await api.POST('/companies/{companyId}/reduced-hours', {
      params: { path: { companyId } },
      body,
    });
    check(response, error);
  });
}

export function useDeleteReducedHours(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/reduced-hours/{id}', {
      params: { path: { id } },
    });
    check(response, error);
  });
}
