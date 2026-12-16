package vn.hrmpig.attendance.internal.entity;

import java.time.LocalTime;
import java.util.List;
import vn.hrmpig.attendance.ShiftSession;

/**
 * Editable fields of a {@link Shift}.
 *
 * @param name display name
 * @param startTime scheduled start
 * @param endTime scheduled end
 * @param breakMinutes break duration in minutes
 * @param lateGraceMinutes late grace in minutes (0..120)
 * @param earlyLeaveGraceMinutes early-leave grace in minutes (0..120)
 * @param sessions weekly sessions; empty for a legacy shift
 */
public record ShiftSettings(
    String name,
    LocalTime startTime,
    LocalTime endTime,
    int breakMinutes,
    int lateGraceMinutes,
    int earlyLeaveGraceMinutes,
    List<ShiftSession> sessions) {}
