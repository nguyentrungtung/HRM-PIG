import {
  useMutation,
  useQuery,
  useQueryClient,
  type UseMutationResult,
  type UseQueryResult,
} from '@tanstack/react-query';
import { api, ApiError, ensureCsrf } from '../../../shared/api/client';
import type { components } from '../../../shared/api/schema';
import { calendarKeys } from './useCalendarApi';

export type MeetingRoom = components['schemas']['MeetingRoomResponse'];
export type MeetingRoomRequest = components['schemas']['MeetingRoomRequest'];
export type RoomBooking = components['schemas']['RoomBookingResponse'];
export type RoomBookingRequest = components['schemas']['RoomBookingRequest'];
export type RoomBookingStatus = components['schemas']['RoomBookingStatus'];
export type RoomSchedule = components['schemas']['RoomScheduleResponse'];
export type RoomScheduleBooking = components['schemas']['RoomScheduleBooking'];
export type BookingSlotSuggestion = components['schemas']['BookingSlotSuggestion'];
type Problem = components['schemas']['Problem'];

export const meetingRoomKeys = {
  all: ['meeting-rooms'] as const,
  rooms: (companyId: string | undefined, includeInactive: boolean) =>
    [...meetingRoomKeys.all, 'rooms', companyId ?? '', includeInactive] as const,
  schedule: (companyId: string | undefined, date: string) =>
    [...meetingRoomKeys.all, 'schedule', companyId ?? '', date] as const,
  mine: (companyId: string | undefined) =>
    [...meetingRoomKeys.all, 'mine', companyId ?? ''] as const,
};

const ERR_KEYS: Partial<Record<string, string>> = {
  CAL_BOOKING_INVALID_SLOT: 'meetingRoom.errors.invalidSlot',
  CAL_BOOKING_CONFLICT: 'meetingRoom.errors.conflict',
  CAL_BOOKING_NOT_EDITABLE: 'meetingRoom.errors.notEditable',
  CAL_BOOKING_NOT_FOUND: 'meetingRoom.errors.notFound',
  CAL_BOOKER_NOT_EMPLOYEE: 'meetingRoom.errors.notEmployee',
  CAL_ROOM_NOT_FOUND: 'meetingRoom.errors.roomNotFound',
  CAL_ROOM_INACTIVE: 'meetingRoom.errors.roomInactive',
  CAL_ROOM_NAME_TAKEN: 'meetingRoom.errors.nameTaken',
  CAL_INVALID_AUDIENCE: 'meetingRoom.errors.invalidAttendees',
  COMMON_CONFLICT: 'meetingRoom.errors.stale',
  COMMON_FORBIDDEN: 'meetingRoom.errors.forbidden',
};

export function meetingRoomErrorKey(err: Error): string {
  const mapped = err instanceof ApiError && err.code ? ERR_KEYS[err.code] : undefined;
  return mapped ?? 'meetingRoom.errors.failed';
}

/** Free slots offered with a CAL_BOOKING_CONFLICT problem (FR-50). */
export function bookingSuggestions(err: Error | null): BookingSlotSuggestion[] {
  if (!(err instanceof ApiError) || err.code !== 'CAL_BOOKING_CONFLICT') {
    return [];
  }
  const raw = err.properties.suggestions;
  return Array.isArray(raw) ? (raw as BookingSlotSuggestion[]) : [];
}

function fail(response: Response, error: Problem | undefined): never {
  const { code, ...properties } = error ?? {};
  throw new ApiError(response.status, code, properties);
}

function useInvalidateAll(): () => Promise<void> {
  const qc = useQueryClient();
  return async () => {
    await Promise.all([
      qc.invalidateQueries({ queryKey: meetingRoomKeys.all }),
      qc.invalidateQueries({ queryKey: calendarKeys.all }),
    ]);
  };
}

export function useMeetingRooms(
  companyId: string | undefined,
  includeInactive = false,
): UseQueryResult<MeetingRoom[]> {
  return useQuery({
    queryKey: meetingRoomKeys.rooms(companyId, includeInactive),
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/meeting-rooms', {
        params: { path: { companyId: companyId ?? '' }, query: { includeInactive } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useRoomSchedule(
  companyId: string | undefined,
  date: string,
): UseQueryResult<RoomSchedule> {
  return useQuery({
    queryKey: meetingRoomKeys.schedule(companyId, date),
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET(
        '/companies/{companyId}/meeting-rooms/schedule',
        { params: { path: { companyId: companyId ?? '' }, query: { date } } },
      );
      return data ?? fail(response, error);
    },
  });
}

export function useMyRoomBookings(companyId: string | undefined): UseQueryResult<RoomBooking[]> {
  return useQuery({
    queryKey: meetingRoomKeys.mine(companyId),
    enabled: companyId !== undefined,
    queryFn: async () => {
      const { data, error, response } = await api.GET('/companies/{companyId}/room-bookings/mine', {
        params: { path: { companyId: companyId ?? '' } },
      });
      return data ?? fail(response, error);
    },
  });
}

export function useSaveRoomBooking(
  companyId: string | undefined,
): UseMutationResult<RoomBooking, Error, { id?: string; body: RoomBookingRequest }> {
  const invalidate = useInvalidateAll();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      if (id) {
        const { data, error, response } = await api.PUT('/room-bookings/{id}', {
          params: { path: { id } },
          body,
        });
        return data ?? fail(response, error);
      }
      const { data, error, response } = await api.POST('/companies/{companyId}/room-bookings', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: invalidate,
  });
}

export function useCancelRoomBooking(): UseMutationResult<RoomBooking, Error, string> {
  const invalidate = useInvalidateAll();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { data, error, response } = await api.POST('/room-bookings/{id}/cancel', {
        params: { path: { id } },
      });
      return data ?? fail(response, error);
    },
    onSuccess: invalidate,
  });
}

export function useSaveMeetingRoom(
  companyId: string | undefined,
): UseMutationResult<MeetingRoom, Error, { id?: string; body: MeetingRoomRequest }> {
  const invalidate = useInvalidateAll();
  return useMutation({
    mutationFn: async ({ id, body }) => {
      await ensureCsrf();
      if (id) {
        const { data, error, response } = await api.PUT('/meeting-rooms/{id}', {
          params: { path: { id } },
          body,
        });
        return data ?? fail(response, error);
      }
      const { data, error, response } = await api.POST('/companies/{companyId}/meeting-rooms', {
        params: { path: { companyId: companyId ?? '' } },
        body,
      });
      return data ?? fail(response, error);
    },
    onSuccess: invalidate,
  });
}

export function useDeleteMeetingRoom(): UseMutationResult<void, Error, string> {
  const invalidate = useInvalidateAll();
  return useMutation({
    mutationFn: async (id) => {
      await ensureCsrf();
      const { error, response } = await api.DELETE('/meeting-rooms/{id}', {
        params: { path: { id } },
      });
      if (!response.ok) {
        fail(response, error);
      }
    },
    onSuccess: invalidate,
  });
}
