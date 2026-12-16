package vn.hrmpig.attendance;

import java.math.BigDecimal;

/**
 * Monthly attendance totals of one employee for payroll calculation and dry-run (BR-26, BR-27).
 *
 * @param timesheetStatus {@code DRAFT} or {@code CLOSED}
 * @param standardUnits expected standard work units in the month
 * @param workUnits actual worked units
 * @param paidUnits work units plus paid leaves and public holidays
 * @param annualLeaveUnits annual leave units taken
 * @param holidayUnits public holiday units
 * @param unpaidUnits unpaid leave units
 * @param lateMinutes total minutes late
 * @param earlyMinutes total minutes left early
 * @param overtimeWeekdayHours approved overtime hours on normal workdays
 * @param overtimeWeeklyOffHours approved overtime hours on weekly days off
 * @param overtimeHolidayHours approved overtime hours on public holidays
 */
public record EmployeeTimesheetSummary(
    String timesheetStatus,
    BigDecimal standardUnits,
    BigDecimal workUnits,
    BigDecimal paidUnits,
    BigDecimal annualLeaveUnits,
    BigDecimal holidayUnits,
    BigDecimal unpaidUnits,
    int lateMinutes,
    int earlyMinutes,
    BigDecimal overtimeWeekdayHours,
    BigDecimal overtimeWeeklyOffHours,
    BigDecimal overtimeHolidayHours) {}
