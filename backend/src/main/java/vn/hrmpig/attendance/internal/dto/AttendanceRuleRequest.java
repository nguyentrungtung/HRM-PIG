package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * The timesheet rule as HR saves it (TASK-036 §3 B).
 *
 * @param lateBuckets ascending late thresholds in minutes
 * @param lateStayFromMinutes staying after the shift counts from this many minutes
 * @param loseSessionAfterMinutes late or early by more than this loses the session; null = off
 * @param explainWindowDays days to explain after the draft is published
 * @param overtimeRateWeekday overtime percent on a workday
 * @param overtimeRateWeeklyOff overtime percent on a weekly day off
 * @param overtimeRateHoliday overtime percent on a holiday
 * @param standardDaysFixed fixed monthly standard units; null = from the shift calendar
 * @param symbols the company's own symbols by code
 * @param version the version read last; null for the first save
 */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record AttendanceRuleRequest(
    @NotNull @Size(max = 5) List<@NotNull @Min(1) @Max(480) Integer> lateBuckets,
    @Min(0) @Max(240) int lateStayFromMinutes,
    @Min(1) @Max(480) Integer loseSessionAfterMinutes,
    @Min(0) @Max(31) int explainWindowDays,
    @Min(100) @Max(1000) int overtimeRateWeekday,
    @Min(100) @Max(1000) int overtimeRateWeeklyOff,
    @Min(100) @Max(1000) int overtimeRateHoliday,
    @DecimalMin("1") @DecimalMax("31") BigDecimal standardDaysFixed,
    @NotNull @Size(max = 40) Map<String, @NotBlank @Size(max = 5) String> symbols,
    Long version) {}
