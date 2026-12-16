package vn.hrmpig.calendar.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.calendar.internal.entity.RoomBookingStatus;

/** A room booking with its room, booker and attendees (US-40, US-41). */
public record RoomBookingResponse(
    UUID id,
    UUID companyId,
    UUID roomId,
    String roomName,
    String title,
    String description,
    Instant startAt,
    Instant endAt,
    RoomBookingStatus status,
    UUID bookerAccountId,
    String bookerName,
    List<AttendeeLabel> attendees,
    UUID requestId,
    String rejectionReason,
    boolean editable,
    long version) {}
