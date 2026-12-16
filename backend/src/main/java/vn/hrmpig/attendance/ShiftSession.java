package vn.hrmpig.attendance;

import java.math.BigDecimal;
import java.time.LocalTime;

/**
 * One working session of a shift on one weekday (TASK-036 Q11): a morning or afternoon half, or a
 * single full session (overnight or no lunch split).
 *
 * @param isoDow ISO day of week, 1 = Monday .. 7 = Sunday
 * @param kind morning, afternoon or full
 * @param start session start
 * @param end session end (before {@code start} only for an overnight FULL session)
 */
public record ShiftSession(int isoDow, Kind kind, LocalTime start, LocalTime end) {

  private static final BigDecimal HALF = new BigDecimal("0.5");

  /** Which part of the working day the session is. */
  public enum Kind {
    /** Morning half, worth 0.5 day. */
    MORNING,
    /** Afternoon half, worth 0.5 day. */
    AFTERNOON,
    /** Whole day in one session, worth 1 day. */
    FULL
  }

  /** Workday units this session is worth: 0.5 for a half, 1 for a full session. */
  public BigDecimal units() {
    return kind == Kind.FULL ? BigDecimal.ONE : HALF;
  }

  /** True when the session crosses midnight. */
  public boolean overnight() {
    return end.isBefore(start);
  }
}
