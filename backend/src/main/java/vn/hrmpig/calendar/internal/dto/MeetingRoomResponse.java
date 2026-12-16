package vn.hrmpig.calendar.internal.dto;

import java.util.UUID;

/** A meeting room (US-40). */
public record MeetingRoomResponse(
    UUID id,
    UUID companyId,
    String name,
    int capacity,
    String equipment,
    String location,
    boolean requiresApproval,
    boolean active,
    long version) {}
