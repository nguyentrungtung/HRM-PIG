package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * Payload to update a company's weekly days off (US-19, BR-15).
 *
 * @param weeklyDaysOff 1..7 ISO day-of-week integers (1=Monday..7=Sunday)
 */
public record WorkScheduleRequest(@NotEmpty @Size(min = 1, max = 7) List<Integer> weeklyDaysOff) {}
