package vn.hrmpig.calendar.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.calendar.internal.entity.CalendarAudienceType;
import vn.hrmpig.calendar.internal.entity.CalendarEventScope;
import vn.hrmpig.calendar.internal.entity.RecurrenceRule;

/** Request payload for creating or updating a company or personal calendar event. */
public record CalendarEventRequest(
    @NotNull CalendarEventScope scope,
    @NotBlank @Size(max = 200) String title,
    @Size(max = 2000) String description,
    @Size(max = 200) String location,
    @NotNull Instant startAt,
    @NotNull Instant endAt,
    Boolean allDay,
    RecurrenceRule recurrenceRule,
    LocalDate recurrenceUntil,
    @Min(0) @Max(10080) Integer remindMinutesBefore,
    CalendarAudienceType audienceType,
    List<UUID> unitIds,
    List<UUID> employeeIds,
    Long version) {}
