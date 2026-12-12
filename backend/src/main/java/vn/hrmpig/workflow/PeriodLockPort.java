package vn.hrmpig.workflow;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Whether a timesheet period is closed (BR-17). TASK-028 ships an implementation that never locks;
 * TASK-036 provides the real one.
 */
public interface PeriodLockPort {

  /**
   * Whether any day of the range lies in a closed period.
   *
   * @param companyId the company
   * @param from first day
   * @param to last day
   * @return {@code true} when a request for these days must be refused
   */
  boolean locked(UUID companyId, LocalDate from, LocalDate to);
}
