package vn.hrmpig.attendance.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * One employee's line of the timesheet.
 *
 * @param employeeId the employee
 * @param employeeCode employee code
 * @param fullName full name
 * @param unitId current unit
 * @param unitName current unit's name
 * @param days one cell per day of the month
 * @param totals month totals
 */
public record TimesheetRowResponse(
    UUID employeeId,
    String employeeCode,
    String fullName,
    UUID unitId,
    String unitName,
    List<TimesheetDayDto> days,
    TimesheetTotalsDto totals) {}
