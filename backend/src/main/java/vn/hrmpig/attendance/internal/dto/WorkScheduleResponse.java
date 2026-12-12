package vn.hrmpig.attendance.internal.dto;

import java.util.List;
import java.util.UUID;

/**
 * Company work-schedule summary including monthly standard workdays (US-19, BR-15).
 *
 * @param companyId company
 * @param weeklyDaysOff ISO days of week off (1=Monday..7=Sunday)
 * @param year reference year for {@code standardWorkdays}
 * @param month reference month (1..12) for {@code standardWorkdays}
 * @param standardWorkdays standard workdays in {@code year-month}
 */
public record WorkScheduleResponse(
    UUID companyId, List<Integer> weeklyDaysOff, int year, int month, int standardWorkdays) {}
