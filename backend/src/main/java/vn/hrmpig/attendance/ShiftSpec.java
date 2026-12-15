package vn.hrmpig.attendance;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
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
 * @param sessions weekly sessions (TASK-036 Q11); empty = legacy shift that works every day except
 *     the company's weekly days off, split at the break
 */
public record ShiftSpec(
    UUID id,
    String name,
    LocalTime startTime,
    LocalTime endTime,
    int breakMinutes,
    int lateGraceMinutes,
    int earlyLeaveGraceMinutes,
    List<ShiftSession> sessions) {

  private static final int MINUTES_PER_DAY = 24 * 60;

  /** Copies {@code sessions} so the spec stays immutable. */
  public ShiftSpec {
    sessions = sessions == null ? List.of() : List.copyOf(sessions);
  }

  /** A legacy shift without weekly sessions. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public ShiftSpec(
      UUID id,
      String name,
      LocalTime startTime,
      LocalTime endTime,
      int breakMinutes,
      int lateGraceMinutes,
      int earlyLeaveGraceMinutes) {
    this(
        id,
        name,
        startTime,
        endTime,
        breakMinutes,
        lateGraceMinutes,
        earlyLeaveGraceMinutes,
        List.of());
  }

  /**
   * Sessions worked on {@code day}, morning first. An empty list means a weekly day off of this
   * shift (Q14).
   *
   * @param day the weekday
   * @param companyDaysOffIso company weekly days off (ISO), used only by legacy shifts
   * @return the sessions of that weekday
   */
  public List<ShiftSession> sessionsOn(DayOfWeek day, Set<Integer> companyDaysOffIso) {
    int isoDow = day.getValue();
    if (!sessions.isEmpty()) {
      return sessions.stream()
          .filter(s -> s.isoDow() == isoDow)
          .sorted(Comparator.comparing(ShiftSession::kind))
          .toList();
    }
    if (companyDaysOffIso.contains(isoDow)) {
      return List.of();
    }
    if (breakMinutes <= 0 || overnight()) {
      return List.of(new ShiftSession(isoDow, ShiftSession.Kind.FULL, startTime, endTime));
    }
    int half = (durationMinutes() - breakMinutes) / 2;
    LocalTime morningEnd = startTime.plusMinutes(half);
    return List.of(
        new ShiftSession(isoDow, ShiftSession.Kind.MORNING, startTime, morningEnd),
        new ShiftSession(
            isoDow, ShiftSession.Kind.AFTERNOON, morningEnd.plusMinutes(breakMinutes), endTime));
  }

  /** Workday units of {@code day}: sum of its sessions (0, 0.5 or 1). */
  public BigDecimal unitsOn(DayOfWeek day, Set<Integer> companyDaysOffIso) {
    return sessionsOn(day, companyDaysOffIso).stream()
        .map(ShiftSession::units)
        .reduce(BigDecimal.ZERO, BigDecimal::add);
  }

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
