package vn.hrmpig.attendance.internal.dto;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** One day in the employee's "My Attendance" monthly calendar (US-20 AC3, BR-16). */
public record MyAttendanceDayDto(
    LocalDate date,
    String shiftName,
    LocalTime shiftStart,
    LocalTime shiftEnd,
    boolean weekend,
    boolean holiday,
    int workday,
    int lateMinutes,
    int earlyLeaveMinutes,
    List<PunchResponse> punches) {}
