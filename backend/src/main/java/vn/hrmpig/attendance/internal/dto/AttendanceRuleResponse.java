package vn.hrmpig.attendance.internal.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * The timesheet rule in force (TASK-036 §3 B).
 *
 * @param companyId the company
 * @param lateBuckets ascending late thresholds in minutes
 * @param lateStayFromMinutes staying after the shift counts from this many minutes
 * @param loseSessionAfterMinutes lose-a-session threshold; null = off
 * @param explainWindowDays days to explain after the draft is published
 * @param overtimeRateWeekday overtime percent on a workday
 * @param overtimeRateWeeklyOff overtime percent on a weekly day off
 * @param overtimeRateHoliday overtime percent on a holiday
 * @param standardDaysFixed fixed monthly standard units; null = from the shift calendar
 * @param legend every code with its symbol, in legend order
 * @param version null until the company saves its own rule
 */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record AttendanceRuleResponse(
    UUID companyId,
    List<Integer> lateBuckets,
    int lateStayFromMinutes,
    Integer loseSessionAfterMinutes,
    int explainWindowDays,
    int overtimeRateWeekday,
    int overtimeRateWeeklyOff,
    int overtimeRateHoliday,
    BigDecimal standardDaysFixed,
    List<AttendanceSymbolDto> legend,
    Long version) {}
