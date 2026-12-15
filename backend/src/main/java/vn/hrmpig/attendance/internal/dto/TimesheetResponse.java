package vn.hrmpig.attendance.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * The timesheet of a company-month (TASK-036 §3 E).
 *
 * @param companyId the company
 * @param month YYYY-MM
 * @param status DRAFT, CLOSED or PREVIEW
 * @param computedAt when it was last computed
 * @param computedByName who computed it
 * @param closedAt when it was closed, or null
 * @param closedByName who closed it, or null
 * @param versions how many times it was closed (AC32)
 * @param lateBuckets thresholds of the late counts
 * @param legend every code with its symbol
 * @param rows the employees inside the caller's data scope
 */
public record TimesheetResponse(
    UUID companyId,
    String month,
    String status,
    Instant computedAt,
    String computedByName,
    Instant closedAt,
    String closedByName,
    int versions,
    List<Integer> lateBuckets,
    List<AttendanceSymbolDto> legend,
    List<TimesheetRowResponse> rows) {}
