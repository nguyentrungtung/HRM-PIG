package vn.hrmpig.calendar.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;

/** Active rooms and the live bookings holding them on one day (US-40 grid). */
public record RoomScheduleResponse(
    LocalDate date, List<MeetingRoomResponse> rooms, List<Booking> bookings) {

  /** A live booking on the grid. */
  public record Booking(
      UUID id,
      UUID roomId,
      String title,
      String bookerName,
      Instant startAt,
      Instant endAt,
      RoomBookingStatus status,
      boolean mine) {}
}
