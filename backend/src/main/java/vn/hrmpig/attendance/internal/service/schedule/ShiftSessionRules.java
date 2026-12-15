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
    for (ShiftSession s : sessions) {
      if (s.isoDow() < 1 || s.isoDow() > 7 || s.kind() == null) {
        throw invalid("Weekday must be 1..7 and kind is required");
      }
      if (s.start() == null || s.end() == null || s.start().equals(s.end())) {
        throw invalid("Session start and end must differ");
      }
      if (s.kind() != Kind.FULL && s.overnight()) {
        throw invalid("Only a FULL session may cross midnight");
      }
    }
    Map<Integer, List<ShiftSession>> byDay =
        sessions.stream().collect(Collectors.groupingBy(ShiftSession::isoDow));
    byDay.forEach((dow, day) -> checkDay(day));
  }

  private static void checkDay(List<ShiftSession> day) {
    Set<Kind> kinds = EnumSet.noneOf(Kind.class);
    for (ShiftSession s : day) {
      if (!kinds.add(s.kind())) {
        throw invalid("Each session kind appears at most once a day");
      }
    }
    if (kinds.contains(Kind.FULL) && kinds.size() > 1) {
      throw invalid("A FULL session cannot be combined with a half session");
    }
    if (kinds.size() == 2) {
      ShiftSession morning = find(day, Kind.MORNING);
      ShiftSession afternoon = find(day, Kind.AFTERNOON);
      if (morning.end().isAfter(afternoon.start())) {
        throw invalid("Morning must end before the afternoon starts");
      }
    }
  }

  private static ShiftSession find(List<ShiftSession> day, Kind kind) {
    return day.stream().filter(s -> s.kind() == kind).findFirst().orElseThrow();
  }

  private static BusinessException invalid(String detail) {
    return new BusinessException(AttendanceErrorCode.SHIFT_SESSION_INVALID, detail);
  }
}
