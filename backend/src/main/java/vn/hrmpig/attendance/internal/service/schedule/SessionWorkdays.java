package vn.hrmpig.attendance.internal.service.schedule;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;

/** Pure count of the working days a leave covers, by shift session (TASK-036 AC25). */
public final class SessionWorkdays {

  private SessionWorkdays() {}

  /**
   * Sums the units of the sessions inside {@code [from fromHalf, to toHalf]}, skipping holidays. A
   * FULL session counts when the day is taken whole; without a shift the company days off decide.
   */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public static BigDecimal count(
      LocalDate from,
      Half fromHalf,
      LocalDate to,
      Half toHalf,
      Function<LocalDate, Optional<ShiftSpec>> shiftOn,
      Set<Integer> companyDaysOffIso,
      Set<LocalDate> holidays) {
    BigDecimal total = BigDecimal.ZERO;
    for (LocalDate day = from; !day.isAfter(to); day = day.plusDays(1)) {
      if (holidays.contains(day)) {
        continue;
      }
      Half first = day.equals(from) ? fromHalf : Half.MORNING;
      Half last = day.equals(to) ? toHalf : Half.AFTERNOON;
      total = total.add(unitsTaken(day, first, last, shiftOn, companyDaysOffIso));
    }
    return total;
  }

  private static BigDecimal unitsTaken(
      LocalDate day,
      Half first,
      Half last,
      Function<LocalDate, Optional<ShiftSpec>> shiftOn,
      Set<Integer> companyDaysOffIso) {
    if (first.compareTo(last) > 0) {
      return BigDecimal.ZERO;
    }
    Optional<ShiftSpec> shift = shiftOn.apply(day);
    if (shift.isEmpty()) {
      if (companyDaysOffIso.contains(day.getDayOfWeek().getValue())) {
        return BigDecimal.ZERO;
      }
      return first == last ? new BigDecimal("0.5") : BigDecimal.ONE;
    }
    BigDecimal units = BigDecimal.ZERO;
    for (ShiftSession session : shift.get().sessionsOn(day.getDayOfWeek(), companyDaysOffIso)) {
      if (covers(session, first, last)) {
        units = units.add(session.units());
      }
    }
    return units;
  }

  private static boolean covers(ShiftSession session, Half first, Half last) {
    return switch (session.kind()) {
      case MORNING -> first == Half.MORNING;
      case AFTERNOON -> last == Half.AFTERNOON;
      case FULL -> first == Half.MORNING && last == Half.AFTERNOON;
    };
  }
}
