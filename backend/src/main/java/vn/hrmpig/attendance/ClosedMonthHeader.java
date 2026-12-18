package vn.hrmpig.attendance;

import java.time.Instant;
import java.util.UUID;

/**
 * Lightweight metadata of a {@code CLOSED} monthly timesheet without deserializing the full
 * employee snapshot JSONB (FR-43, BR-29, TASK-079 Q4 optimization).
 *
 * @param timesheetId closed {@code att_timesheet.id}
 * @param versionNumber closed snapshot version number
 * @param closedAt timestamp when the timesheet was closed
 */
public record ClosedMonthHeader(UUID timesheetId, int versionNumber, Instant closedAt) {}
