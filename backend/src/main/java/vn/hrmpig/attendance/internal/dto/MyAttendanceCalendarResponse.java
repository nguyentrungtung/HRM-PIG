package vn.hrmpig.attendance.internal.dto;

import java.util.List;
import java.util.UUID;

/** Monthly summary and daily punches for the signed-in employee (US-20 AC3). */
public record MyAttendanceCalendarResponse(
    String month,
    UUID employeeId,
    String employeeName,
    int standardWorkdays,
    int totalWorkdays,
    int totalLateMinutes,
    int totalEarlyLeaveMinutes,
    List<MyAttendanceDayDto> days) {}
