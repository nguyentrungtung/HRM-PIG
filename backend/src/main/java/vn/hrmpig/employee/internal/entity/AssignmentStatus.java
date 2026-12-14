package vn.hrmpig.employee.internal.entity;

import java.time.LocalDate;

/** Status of a work-history row on a given day, derived from its dates. */
public enum AssignmentStatus {
  /** Starts after the day. */
  PENDING,
  /** Held on the day. */
  CURRENT,
  /** Ended before the day. */
  ENDED;

  /** Status of a row from {@code start} to {@code end} (open when null) on {@code today}. */
  public static AssignmentStatus of(LocalDate start, LocalDate end, LocalDate today) {
    if (start.isAfter(today)) {
      return PENDING;
    }
    return end != null && end.isBefore(today) ? ENDED : CURRENT;
  }
}
