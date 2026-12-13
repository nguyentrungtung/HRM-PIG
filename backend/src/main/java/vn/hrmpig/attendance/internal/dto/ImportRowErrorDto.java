package vn.hrmpig.attendance.internal.dto;

/** Row-level error returned when importing a timekeeper file (US-21 AC2). */
public record ImportRowErrorDto(
    int rowNumber, String attendanceCode, String rawTimestamp, String reason) {}
