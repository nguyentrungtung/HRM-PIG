package vn.hrmpig.attendance.internal.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Totals a Wise Eye timekeeper computed for one employee, kept for comparison (TASK-036 AC8).
 *
 * @param employeeId matched employee, or {@code null}
 * @param attendanceCode code in the machine
 * @param employeeName name in the machine
 * @param unit unit heading in the file
 * @param periodFrom first day
 * @param periodTo last day
 * @param totals values by key
 */
public record MachineTotalResponse(
    UUID employeeId,
    String attendanceCode,
    String employeeName,
    String unit,
    LocalDate periodFrom,
    LocalDate periodTo,
    Map<String, BigDecimal> totals) {}
