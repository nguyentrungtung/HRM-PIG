package vn.hrmpig.calendar.internal.dto;

import java.util.UUID;

/** Display label of an invited unit or employee on event details. */
public record AttendeeLabel(UUID id, String name) {}
