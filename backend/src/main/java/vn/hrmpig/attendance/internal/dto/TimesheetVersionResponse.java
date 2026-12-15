package vn.hrmpig.attendance.internal.dto;

import java.time.Instant;

/**
 * One closing of the month (TASK-036 AC32).
 *
 * @param number 1 for the first close
 * @param closedAt when closed
 * @param closedByName who closed it
 * @param closeReason why it was closed with requests still waiting, or null
 * @param reopenedAt when reopened, or null while this is the closed sheet
 * @param reopenedByName who reopened it, or null
 * @param reopenReason why it was reopened, or null
 * @param sheet the sheet as closed, limited to the caller's scope; null in lists
 */
public record TimesheetVersionResponse(
    int number,
    Instant closedAt,
    String closedByName,
    String closeReason,
    Instant reopenedAt,
    String reopenedByName,
    String reopenReason,
    TimesheetResponse sheet) {}
