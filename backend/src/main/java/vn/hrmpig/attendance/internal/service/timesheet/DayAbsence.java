package vn.hrmpig.attendance.internal.service.timesheet;

import vn.hrmpig.attendance.ShiftSession;

/**
 * An approved request that covers one day, by half (TASK-036 Q11, AC24).
 *
 * @param kind why the employee is away
 * @param morning covers the morning half
 * @param afternoon covers the afternoon half
 */
public record DayAbsence(AbsenceKind kind, boolean morning, boolean afternoon) {

  /** True when the request covers {@code session}; a whole-day session needs both halves. */
  boolean covers(ShiftSession session) {
    return switch (session.kind()) {
      case MORNING -> morning;
      case AFTERNOON -> afternoon;
      case FULL -> morning && afternoon;
    };
  }
}
