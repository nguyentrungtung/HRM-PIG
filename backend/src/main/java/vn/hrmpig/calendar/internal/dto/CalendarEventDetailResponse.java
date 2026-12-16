package vn.hrmpig.calendar.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;

/** Detailed view of a persisted company or personal calendar event. */
public record CalendarEventDetailResponse(
    UUID id,
    UUID companyId,
    CalendarEventScope scope,
    UUID ownerAccountId,
    String title,
    String description,
    String location,
    Instant startAt,
    Instant endAt,
    boolean allDay,
    RecurrenceRule recurrenceRule,
    LocalDate recurrenceUntil,
    Integer remindMinutesBefore,
    CalendarAudienceType audienceType,
    List<AttendeeLabel> units,
    List<AttendeeLabel> employees,
    boolean editable,
    long version) {}
