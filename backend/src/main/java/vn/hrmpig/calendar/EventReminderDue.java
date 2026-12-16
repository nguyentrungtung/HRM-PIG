package vn.hrmpig.calendar;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Published through the Spring Modulith outbox when a calendar event reaches its reminder time
 * (US-44, FR-54, BR-36).
 */
public record EventReminderDue(
    UUID eventId,
    UUID groupId,
    UUID companyId,
    String title,
    Instant occurrenceStartAt,
    Instant occurrenceEndAt,
    String location,
    Set<UUID> recipientAccountIds) {}
