package vn.hrmpig.attendance.internal.service.schedule;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSession.Kind;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.shared.BusinessException;

/** Validates the weekly sessions of a shift (TASK-036 Q11). */
public final class ShiftSessionRules {

  private ShiftSessionRules() {}

  /**
   * Checks every weekday: ISO 1..7, each kind at most once, FULL alone, halves not overnight and
   * the morning ending no later than the afternoon starts.
   *
   * @param sessions the sessions to check
   * @throws BusinessException {@code SHIFT_SESSION_INVALID} on the first violation
   */
  public static void validate(List<ShiftSession> sessions) {
    sessions.forEach(ShiftSessionRules::checkSession);
    Map<Integer, List<ShiftSession>> byDay =
        sessions.stream().collect(Collectors.groupingBy(ShiftSession::isoDow));
    byDay.values().forEach(ShiftSessionRules::checkDay);
  }

  private static void checkSession(ShiftSession s) {
    boolean validDay = s.isoDow() >= 1 && s.isoDow() <= 7 && s.kind() != null;
    require(validDay, "Weekday must be 1..7 and kind is required");
    boolean hasSpan = s.start() != null && s.end() != null && !s.start().equals(s.end());
    require(hasSpan, "Session start and end must differ");
    require(s.kind() == Kind.FULL || !s.overnight(), "Only a FULL session may cross midnight");
  }

  private static void checkDay(List<ShiftSession> day) {
    Set<Kind> kinds = EnumSet.noneOf(Kind.class);
    day.forEach(s -> require(kinds.add(s.kind()), "Each session kind appears at most once a day"));
    require(
        !kinds.contains(Kind.FULL) || kinds.size() == 1,
        "A FULL session cannot be combined with a half session");
    if (kinds.size() == 2) {
      boolean ordered = !find(day, Kind.MORNING).end().isAfter(find(day, Kind.AFTERNOON).start());
      require(ordered, "Morning must end before the afternoon starts");
    }
  }

  private static void require(boolean condition, String detail) {
    if (!condition) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_SESSION_INVALID, detail);
    }
  }

  private static ShiftSession find(List<ShiftSession> day, Kind kind) {
    return day.stream().filter(s -> s.kind() == kind).findFirst().orElseThrow();
  }
}
