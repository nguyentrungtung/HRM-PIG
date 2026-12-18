package vn.hrmpig.calendar.internal.service;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.internal.dto.BookingSlotSuggestion;
import vn.hrmpig.calendar.internal.entity.MeetingRoom;
import vn.hrmpig.calendar.internal.entity.RoomBooking;
import vn.hrmpig.calendar.internal.repository.MeetingRoomRepository;
import vn.hrmpig.calendar.internal.repository.RoomBookingRepository;
import vn.hrmpig.calendar.internal.service.FreeSlotFinder.Slot;
import vn.hrmpig.shared.BusinessException;

/**
 * Serialises meeting-room booking writes with UUID-ordered {@code PESSIMISTIC_WRITE} row locks
 * (TASK-090), checks slot overlaps with free-slot suggestions, and maps GiST exclusion constraint
 * violations ({@code 23P01}) to {@code 409 CAL_BOOKING_CONFLICT} (BR-33).
 */
@Component
class RoomBookingSlotGuard {

  private static final String OVERLAP_CONSTRAINT = "ex_cal_booking_room_overlap";
  private static final String EXCLUSION_VIOLATION = "23P01";
  private static final int SUGGESTIONS = 3;

  private final RoomBookingRepository bookings;
  private final MeetingRoomRepository rooms;
  private final Clock clock;

  RoomBookingSlotGuard(RoomBookingRepository bookings, MeetingRoomRepository rooms, Clock clock) {
    this.bookings = bookings;
    this.rooms = rooms;
    this.clock = clock;
  }

  /** Locks current and target room rows in deterministic UUID order to prevent AB/BA deadlocks. */
  MeetingRoom lockTargetRoom(UUID companyId, UUID currentRoomId, UUID targetRoomId) {
    if (currentRoomId.equals(targetRoomId)) {
      return lockRoom(currentRoomId);
    }
    if (currentRoomId.compareTo(targetRoomId) < 0) {
      lockRoom(currentRoomId);
      return lockBookableRoom(companyId, targetRoomId);
    }
    MeetingRoom target = lockBookableRoom(companyId, targetRoomId);
    lockRoom(currentRoomId);
    return target;
  }

  /** Locks an active room belonging to {@code companyId} or throws 404 / 409. */
  MeetingRoom lockBookableRoom(UUID companyId, UUID roomId) {
    MeetingRoom room = lockRoom(roomId);
    if (!room.getCompanyId().equals(companyId)) {
      throw new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found");
    }
    if (!room.isActive()) {
      throw new BusinessException(CalendarErrorCode.ROOM_INACTIVE, "Room is not in use");
    }
    return room;
  }

  /** Locks a room row if present (used when deactivating a room to drain upcoming bookings). */
  void lockRoomIfPresent(UUID roomId) {
    rooms.lockById(roomId);
  }

  /** Rejects overlapping bookings with up to 3 nearby free-slot suggestions on the same day. */
  void ensureFree(UUID roomId, Instant start, Instant end, UUID self) {
    boolean taken =
        bookings.findLiveInRoom(roomId, start, end).stream().anyMatch(b -> !b.getId().equals(self));
    if (!taken) {
      return;
    }
    LocalDate day = start.atZone(RecurrenceExpander.VN_ZONE).toLocalDate();
    List<Slot> busy =
        bookings
            .findLiveInRoom(
                roomId,
                day.atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant(),
                day.plusDays(1).atStartOfDay(RecurrenceExpander.VN_ZONE).toInstant())
            .stream()
            .filter(b -> !b.getId().equals(self))
            .map(b -> new Slot(b.getStartAt(), b.getEndAt()))
            .toList();
    List<BookingSlotSuggestion> suggestions =
        FreeSlotFinder.suggest(start, end, busy, clock.instant(), SUGGESTIONS).stream()
            .map(s -> new BookingSlotSuggestion(s.startAt(), s.endAt()))
            .toList();
    throw conflict(suggestions);
  }

  /** Flushes a booking write and translates GiST exclusion constraint violations to HTTP 409. */
  RoomBooking flushGuarded(RoomBooking booking) {
    try {
      return bookings.saveAndFlush(booking);
    } catch (DataIntegrityViolationException e) {
      if (isOverlap(e)) {
        throw conflict(List.of());
      }
      throw e;
    }
  }

  private MeetingRoom lockRoom(UUID roomId) {
    return rooms
        .lockById(roomId)
        .orElseThrow(
            () -> new BusinessException(CalendarErrorCode.ROOM_NOT_FOUND, "Room not found"));
  }

  private static boolean isOverlap(Throwable e) {
    for (Throwable t = e; t != null; t = t.getCause()) {
      if (t instanceof SQLException sql && EXCLUSION_VIOLATION.equals(sql.getSQLState())) {
        return true;
      }
      if (t.getMessage() != null && t.getMessage().contains(OVERLAP_CONSTRAINT)) {
        return true;
      }
    }
    return false;
  }

  private static BusinessException conflict(List<BookingSlotSuggestion> suggestions) {
    return new BusinessException(
        CalendarErrorCode.BOOKING_CONFLICT,
        "The room is already booked at that time",
        Map.of("suggestions", suggestions));
  }
}
