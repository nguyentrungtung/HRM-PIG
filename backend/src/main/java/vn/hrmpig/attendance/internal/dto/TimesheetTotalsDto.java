package vn.hrmpig.attendance.internal.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * Month totals of one employee (TASK-036 §3 C).
 *
 * @param standardUnits personal standard units, or the company's fixed value
 * @param workUnits units worked
 * @param paidUnits work plus paid absences
 * @param absentUnits units absent without leave
 * @param absenceUnits units by kind of absence
 * @param missingDays days with a missing punch
 * @param lateCounts late days per bucket
 * @param lateMinutes minutes late in all
 * @param earlyCount days left early
 * @param earlyMinutes minutes left early in all
 * @param lateStayMinutes minutes stayed after the shift in all
 * @param overtimeHours overtime hours in all (AC37)
 * @param overtimeWeightedHours overtime hours times their rate (Q8)
 * @param holidayUnits units of holidays
 * @param unpaidUnits units of unpaid leave
 * @param insuranceUnits units paid by social insurance
 * @param noSocialInsurance 14 or more units of unpaid leave (AC33)
 */
public record TimesheetTotalsDto(
    BigDecimal standardUnits,
    BigDecimal workUnits,
    BigDecimal paidUnits,
    BigDecimal absentUnits,
    Map<String, BigDecimal> absenceUnits,
    int missingDays,
    List<Integer> lateCounts,
    int lateMinutes,
    int earlyCount,
    int earlyMinutes,
    int lateStayMinutes,
    BigDecimal overtimeHours,
    BigDecimal overtimeWeightedHours,
    BigDecimal holidayUnits,
    BigDecimal unpaidUnits,
    BigDecimal insuranceUnits,
    boolean noSocialInsurance) {}
