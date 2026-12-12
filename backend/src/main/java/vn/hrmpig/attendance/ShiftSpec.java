package vn.hrmpig.attendance;

import java.time.Duration;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Immutable definition of a work shift for schedule and timesheet calculations (US-19, BR-14).
 *
 * @param id shift id
 * @param name display name
 * @param startTime scheduled start time
 * @param endTime scheduled end time
 * @param breakMinutes unpaid break inside the shift, in minutes
 * @param lateGraceMinutes allowed late arrival without violation (0..120)
 * @param earlyLeaveGraceMinutes allowed early departure without violation (0..120)
 */
public record ShiftSpec(
    UUID id,
    String name,
    LocalTime startTime,
    LocalTime endTime,
    int breakMinutes,
    int lateGraceMinutes,
    int earlyLeaveGraceMinutes) {

  private static final int MINUTES_PER_DAY = 24 * 60;

  /** True when the shift crosses midnight ({@code endTime < startTime}). */
  public boolean overnight() {
    return endTime.isBefore(startTime);
  }

  /** Total span from start to end in minutes (1..1439). */
  public int durationMinutes() {
    if (endTime.isAfter(startTime)) {
      return (int) Duration.between(startTime, endTime).toMinutes();
    }
    int startMins = startTime.getHour() * 60 + startTime.getMinute();
    int endMins = endTime.getHour() * 60 + endTime.getMinute();
    return MINUTES_PER_DAY - startMins + endMins;
  }
}
