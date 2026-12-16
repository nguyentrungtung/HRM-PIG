package vn.hrmpig.calendar.internal.dto;

import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;

/** Unified calendar grid item covering persisted occurrences and BR-36 auto-events. */
public record CalendarOccurrenceResponse(
    String occurrenceKey,
    UUID eventId,
    UUID referenceId,
    EventSourceType sourceType,
    String title,
    String description,
    String location,
    Instant startAt,
    Instant endAt,
    boolean allDay,
    RecurrenceRule recurrenceRule,
    Integer remindMinutesBefore,
    boolean editable) {}
