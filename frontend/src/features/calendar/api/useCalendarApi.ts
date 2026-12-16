import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';

export type CalendarOccurrence = components['schemas']['CalendarOccurrenceResponse'];
export type CalendarEventDetail = components['schemas']['CalendarEventDetailResponse'];
export type CalendarEventRequest = components['schemas']['CalendarEventRequest'];
export type CalendarEventScope = components['schemas']['CalendarEventScope'];
export type CalendarAudienceType = components['schemas']['CalendarAudienceType'];
export type RecurrenceRule = components['schemas']['RecurrenceRule'];
export type EventSourceType = components['schemas']['EventSourceType'];
export type CompanyUnitOption = components['schemas']['Unit'];
export type EmployeeSummaryOption = components['schemas']['EmployeeListItem'];
type Problem = components['schemas']['Problem'];

export const calendarKeys = {
  all: ['calendar'] as const,
  feed: (
    companyId: string | undefined,
    from: string,
    to: string,
    layers: readonly EventSourceType[],
  ) => [...calendarKeys.all, 'feed', companyId ?? '', from, to, ...layers] as const,
  detail: (id: string | undefined) => [...calendarKeys.all, 'detail', id ?? ''] as const,
  units: (companyId: string | undefined) =>
    [...calendarKeys.all, 'units', companyId ?? ''] as const,
  employees: (companyId: string | undefined) =>
    [...calendarKeys.all, 'employees', companyId ?? ''] as const,
};

const ERR_KEYS: Partial<Record<string, string>> = {
  CAL_INVALID_TIME_RANGE: 'calendar.errors.invalidTimeRange',
  CAL_INVALID_RECURRENCE: 'calendar.errors.invalidRecurrence',
  CAL_INVALID_AUDIENCE: 'calendar.errors.invalidAudience',
  COMMON_CONFLICT: 'calendar.errors.conflict',
  COMMON_FORBIDDEN: 'calendar.errors.forbidden',
  COMMON_NOT_FOUND: 'calendar.errors.notFound',
};

export function calendarErrorKey(err: Error): string {
  const mapped = err instanceof ApiError && err.code ? ERR_KEYS[err.code] : undefined;
  return mapped ?? 'calendar.errors.failed';
}

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

export function useCalendarEvents(
  companyId: string | undefined,
  from: string,
  to: string,
  layers: readonly EventSourceType[],
): UseQueryResult<CalendarOccurrence[]> {
  return useQuery({
    queryKey: calendarKeys.feed(companyId, from, to, layers),
    enabled: companyId !== undefined && layers.length > 0,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/calendar/events', {
        params: {
          path: { companyId: companyId ?? '' },
          query: { from, to, layers: [...layers] },
        },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useCalendarEvent(id: string | undefined): UseQueryResult<CalendarEventDetail> {
  return useQuery({
    queryKey: calendarKeys.detail(id),
    enabled: id !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/calendar/events/{id}', {
        params: { path: { id: id ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useCreateCalendarEvent(
  companyId: string | undefined,
): UseMutationResult<CalendarEventDetail, Error, CalendarEventRequest> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (body) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/companies/{companyId}/calendar/events', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: calendarKeys.all }),
  });
}

export function useUpdateCalendarEvent(): UseMutationResult<
  CalendarEventDetail,
  Error,
  { id: string; body: CalendarEventRequest }
> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      const { data, error, response } = await api.PUT('/calendar/events/{id}', {
        params: { path: { id } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: calendarKeys.all }),
  });
}

export function useDeleteCalendarEvent(): UseMutationResult<void, Error, string> {
  const qc = useQueryClient();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/calendar/events/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: () => qc.invalidateQueries({ queryKey: calendarKeys.all }),
  });
}

export function useCalendarUnits(
  companyId: string | undefined,
  enabled: boolean,
): UseQueryResult<CompanyUnitOption[]> {
  return useQuery({
    queryKey: calendarKeys.units(companyId),
    enabled: companyId !== undefined && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/units', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useCalendarEmployees(
  companyId: string | undefined,
  enabled: boolean,
): UseQueryResult<EmployeeSummaryOption[]> {
  return useQuery({
    queryKey: calendarKeys.employees(companyId),
    enabled: companyId !== undefined && enabled,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/employees', {
        params: { query: { companyId, status: 'ACTIVE', size: 100 } },
      });
      return data ? data.content : fail(response, error);
    },
  });
}
