package vn.hrmpig.calendar.internal.service;

import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;

/** Matches employee birth month/day inside a calendar range without exposing birth years. */
final class BirthdayMatcher {

  private BirthdayMatcher() {}

  /** Returns every occurrence date inside {@code [from, to]} for a {@code (month, day)}. */
  static List<LocalDate> matchingDates(int month, int day, LocalDate from, LocalDate to) {
    if (to.isBefore(from)) {
      return List.of();
    }
    List<LocalDate> out = new ArrayList<>();
    for (int year = from.getYear(); year <= to.getYear(); year++) {
      LocalDate date = resolveInYear(year, month, day);
      if (!date.isBefore(from) && !date.isAfter(to)) {
        out.add(date);
      }
    }
    return List.copyOf(out);
  }

  private static LocalDate resolveInYear(int year, int month, int day) {
    if (month == 2 && day == 29 && !Year.isLeap(year)) {
      return LocalDate.of(year, 2, 28);
    }
    return LocalDate.of(year, month, day);
  }
}
