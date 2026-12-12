package vn.hrmpig.attendance.internal.service.schedule;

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
}
