package vn.hrmpig.workflow;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Counts the working days a leave or business-trip request covers, by half day (TASK-036 AC25). The
 * attendance module implements it from the shift sessions and holidays; without it every calendar
 * day counts.
 */
public interface WorkdayCalendarPort {

  /** Half of a working day. */
  enum Half {
    /** The morning session. */
    MORNING,
    /** The afternoon session. */
    AFTERNOON
  }

  /**
   * Working days from {@code from} ({@code fromHalf} on) to {@code to} (up to {@code toHalf}).
   *
   * @param companyId the company
   * @param employeeId the employee whose shift decides the sessions
   * @param from first day
   * @param fromHalf first half taken on {@code from}
   * @param to last day
   * @param toHalf last half taken on {@code to}
   * @return days in steps of 0.5; zero when nothing is worked in the range
   */
  BigDecimal workingDays(
      UUID companyId, UUID employeeId, LocalDate from, Half fromHalf, LocalDate to, Half toHalf);
}
