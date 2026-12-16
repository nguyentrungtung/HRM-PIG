package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * A day of the draft set by hand (TASK-036 AC17).
 *
 * @param codes one code per session of the day, morning first
 * @param lateMinutes late minutes to count (null = 0)
 * @param earlyMinutes early minutes to count (null = 0)
 * @param reason why the day is set by hand
 */
public record TimesheetDayEditRequest(
    @NotNull @Size(min = 1, max = 2) List<@NotBlank @Size(max = 20) String> codes,
    @Min(0) @Max(1440) Integer lateMinutes,
    @Min(0) @Max(1440) Integer earlyMinutes,
    @NotBlank @Size(max = 500) String reason) {}
