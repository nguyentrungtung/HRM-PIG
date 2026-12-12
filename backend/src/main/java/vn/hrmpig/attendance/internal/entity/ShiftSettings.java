package vn.hrmpig.attendance.internal.entity;

import java.time.LocalTime;

/**
 * Editable fields of a {@link Shift}.
 *
 * @param name display name
 * @param startTime scheduled start
 * @param endTime scheduled end
 * @param breakMinutes break duration in minutes
 * @param lateGraceMinutes late grace in minutes (0..120)
 * @param earlyLeaveGraceMinutes early-leave grace in minutes (0..120)
 */
public record ShiftSettings(
    String name,
    LocalTime startTime,
    LocalTime endTime,
    int breakMinutes,
    int lateGraceMinutes,
    int earlyLeaveGraceMinutes) {}
