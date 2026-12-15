package vn.hrmpig.attendance.internal.service.schedule;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.function.Function;
import vn.hrmpig.attendance.ShiftSpec;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;

/** Pure monthly standard-workday calculator (BR-15, US-19 AC7). */
public final class WorkCalendarCalculator {

  private WorkCalendarCalculator() {}

  /**
   * Standard workdays of {@code month}: days of the month that are neither in {@code
   * weeklyDaysOffIso} (ISO 1=Monday..7=Sunday) nor in {@code holidays}. Holidays falling on a
   * weekly day off are counted once, never subtracted twice.
   */
  public static int standardWorkdays(
      YearMonth month, Set<Integer> weeklyDaysOffIso, Set<LocalDate> holidays) {
    int workdays = 0;
    for (int day = 1; day <= month.lengthOfMonth(); day++) {
      LocalDate date = month.atDay(day);
      int isoDow = date.getDayOfWeek().getValue();
      if (!weeklyDaysOffIso.contains(isoDow) && !holidays.contains(date)) {
        workdays++;
      }
    }
    return workdays;
  }

  /**
   * Standard workday units of one employee in {@code month} (TASK-036 AC23): each non-holiday day
   * is worth the units of the shift in force that day (0, 0.5 or 1); without a shift the company
   * weekly days off decide (1 or 0).
   */
  public static BigDecimal standardUnits(
      YearMonth month,
      Function<LocalDate, Optional<ShiftSpec>> shiftOn,
      Set<Integer> companyDaysOffIso,
      Set<LocalDate> holidays) {
    BigDecimal total = BigDecimal.ZERO;
    for (int day = 1; day <= month.lengthOfMonth(); day++) {
      LocalDate date = month.atDay(day);
      if (holidays.contains(date)) {
        continue;
      }
      Optional<ShiftSpec> shift = shiftOn.apply(date);
      if (shift.isPresent()) {
        total = total.add(shift.get().unitsOn(date.getDayOfWeek(), companyDaysOffIso));
      } else if (!companyDaysOffIso.contains(date.getDayOfWeek().getValue())) {
        total = total.add(BigDecimal.ONE);
      }
    }
    return total;
  }
}
