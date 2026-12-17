package vn.hrmpig.calendar.internal.dto;

import java.time.Instant;

/** A free slot offered with a {@code CAL_BOOKING_CONFLICT} problem (FR-50). */
public record BookingSlotSuggestion(Instant startAt, Instant endAt) {}
