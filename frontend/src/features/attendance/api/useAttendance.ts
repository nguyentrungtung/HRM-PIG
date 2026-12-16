import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf, withCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type Shift = components['schemas']['Shift'];
export type ShiftRequest = components['schemas']['ShiftRequest'];
export type Holiday = components['schemas']['Holiday'];
export type HolidayRequest = components['schemas']['HolidayRequest'];
export type HolidayKind = NonNullable<HolidayRequest['kind']>;
export type WorkSchedule = components['schemas']['WorkSchedule'];
export type ShiftAssignment = components['schemas']['ShiftAssignment'];
export type ShiftAssignmentRequest = components['schemas']['ShiftAssignmentRequest'];
export type ShiftAssignmentPage = components['schemas']['ShiftAssignmentPage'];
export type AttendanceLocation = components['schemas']['AttendanceLocationResponse'];
export type AttendanceLocationRequest = components['schemas']['AttendanceLocationRequest'];
export type WebPunchRequest = components['schemas']['WebPunchRequest'];
export type Punch = components['schemas']['PunchResponse'];
export type MyAttendanceDay = components['schemas']['MyAttendanceDayDto'];
export type MyAttendanceCalendar = components['schemas']['MyAttendanceCalendarResponse'];
export type ImportMapping = components['schemas']['ImportMappingResponse'];
export type ImportMappingRequest = components['schemas']['ImportMappingRequest'];
export type ImportRowError = components['schemas']['ImportRowErrorDto'];
export type AttendanceImportResult = components['schemas']['AttendanceImportResultResponse'];
export type ImportBatchSummary = components['schemas']['ImportBatchSummaryResponse'];
export type AttendanceImportFormat = components['schemas']['AttendanceImportFormat'];
export type UnmatchedAttendanceCode = components['schemas']['UnmatchedAttendanceCode'];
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

/** Monthly punch & workday calendar of the signed-in employee (US-20 AC3). */
export function useMyAttendanceCalendar(month: string): UseQueryResult<MyAttendanceCalendar> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'my-calendar', month],
    queryFn: async () => {
      const { data, error, response } = await api.GET('/attendance/my-calendar', {
        params: { query: { month } },
      });
      return data ?? fail(response, error);
    },
  });
}

/** Records a web attendance punch at server time (US-20 AC1, AC2). */
export function useWebPunch(): UseMutationResult<Punch, Error, WebPunchRequest> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (body: WebPunchRequest) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/attendance/punches', { body });
      return data ?? fail(response, error);
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: attendanceKeys.all }),
  });
}

/** Lists branch/unit IP & GPS location rules of a company (BR-18). */
export function useAttendanceLocations(
  companyId: string | undefined,
): UseQueryResult<AttendanceLocation[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'locations', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/attendance-locations',
        {
          params: { path: { companyId: companyId ?? '' } },
        },
      );
      return data ?? fail(response, error);
    },
  });
}

export interface UpsertLocationInput {
  companyId: string;
  unitId: string;
  body: AttendanceLocationRequest;
}

export function useUpsertAttendanceLocation(): UseMutationResult<void, Error, UpsertLocationInput> {
  return useChange(async ({ companyId, unitId, body }: UpsertLocationInput) => {
    const { error, response } = await api.PUT(
      '/companies/{companyId}/attendance-locations/{unitId}',
      {
        params: { path: { companyId, unitId } },
        body,
      },
    );
    check(response, error);
  });
}

export function useDeleteAttendanceLocation(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/attendance-locations/{id}', {
      params: { path: { id } },
    });
    check(response, error);
  });
}

/** Lists timekeeper column-mapping templates of a company (US-21). */
export function useImportMappings(companyId: string | undefined): UseQueryResult<ImportMapping[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'mappings', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/attendance-import-mappings',
        { params: { path: { companyId: companyId ?? '' } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export interface SaveMappingInput {
  companyId: string;
  id?: string;
  body: ImportMappingRequest;
}

export function useSaveImportMapping(): UseMutationResult<void, Error, SaveMappingInput> {
  return useChange(async ({ companyId, id, body }: SaveMappingInput) => {
    if (id === undefined) {
      const { error, response } = await api.POST(
        '/companies/{companyId}/attendance-import-mappings',
        { params: { path: { companyId } }, body },
      );
      check(response, error);
      return;
    }
    const { error, response } = await api.PUT('/attendance-import-mappings/{id}', {
      params: { path: { id } },
      body,
    });
    check(response, error);
  });
}

export function useDeleteImportMapping(): UseMutationResult<void, Error, string> {
  return useChange(async (id: string) => {
    const { error, response } = await api.DELETE('/attendance-import-mappings/{id}', {
      params: { path: { id } },
    });
    check(response, error);
  });
}

/** Lists recent timekeeper import batches of a company (US-21). */
export function useRecentImports(
  companyId: string | undefined,
): UseQueryResult<ImportBatchSummary[]> {
  return useQuery({
    queryKey: [...attendanceKeys.all, 'imports', companyId],
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/attendance-imports', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export interface ImportFileInput {
  companyId: string;
  /** WISE_EYE_ON39 reads the machine's monthly statement as is; COLUMNS needs `mappingId`. */
  format: AttendanceImportFormat;
  mappingId?: string;
  file: File;
}

function importUrl({ companyId, format, mappingId }: ImportFileInput): string {
  const query = new URLSearchParams({ format });
  if (mappingId !== undefined) {
    query.set('mappingId', mappingId);
  }
  return `${window.location.origin}/api/v1/companies/${encodeURIComponent(companyId)}/attendance-imports?${query.toString()}`;
}

/** Uploads a timekeeper file for batch import (US-21 AC1-AC3, TASK-036 AC7-AC10). */
export function useImportAttendanceFile(): UseMutationResult<
  AttendanceImportResult,
  Error,
  ImportFileInput
> {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: async (input: ImportFileInput) => {
      await ensureCsrf();
      const form = new FormData();
      form.append('file', input.file);
      const req = withCsrf(
        new Request(importUrl(input), { method: 'POST', credentials: 'include', body: form }),
        document.cookie,
      );
      const res = await globalThis.fetch(req);
      if (!res.ok) {
        const problem = (await res.json().catch(() => undefined)) as Problem | undefined;
        fail(res, problem);
      }
      return (await res.json()) as AttendanceImportResult;
    },
    onSuccess: () => queryClient.invalidateQueries({ queryKey: attendanceKeys.all }),
  });
}

export interface LinkCodeInput {
  companyId: string;
  attendanceCode: string;
  employeeId: string;
}

/** Gives an employee the attendance code the machine uses for them (TASK-036 AC28). */
export function useLinkAttendanceCode(): UseMutationResult<void, Error, LinkCodeInput> {
  return useChange(async ({ companyId, attendanceCode, employeeId }: LinkCodeInput) => {
    const { error, response } = await api.POST('/companies/{companyId}/attendance-code-links', {
      params: { path: { companyId } },
      body: { attendanceCode, employeeId },
    });
    check(response, error);
  });
}
