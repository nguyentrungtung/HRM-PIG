package vn.hrmpig.attendance.internal.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * One cell of the timesheet (TASK-036 §3 C).
 *
 * @param date the day
 * @param symbol the symbol shown
 * @param standardUnits units the employee should work that day
 * @param workUnits units worked
 * @param lateMinutes minutes late
 * @param earlyMinutes minutes left early
 * @param lateStayMinutes minutes stayed after the shift
 * @param overtimeHours approved overtime hours
 * @param missingData a punch is missing
 * @param flags things HR should look at
 * @param manual the hand-set value, or null
 * @param applyLeave HR ticked "Áp dụng phép" (AC18)
 * @param leaveApplied annual leave days taken from the balance at close
 */
public record TimesheetDayDto(
    LocalDate date,
    String symbol,
    BigDecimal standardUnits,
    BigDecimal workUnits,
    int lateMinutes,
    int earlyMinutes,
    int lateStayMinutes,
    BigDecimal overtimeHours,
    boolean missingData,
    List<String> flags,
    TimesheetDayManualDto manual,
    boolean applyLeave,
    BigDecimal leaveApplied) {}
