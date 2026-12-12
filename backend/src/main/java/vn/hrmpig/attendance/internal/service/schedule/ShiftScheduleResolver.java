package vn.hrmpig.attendance.internal.service.schedule;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import vn.hrmpig.attendance.ShiftSpec;

/**
 * Pure shift resolver and punch work-date classifier (US-19 AC1, AC2, BR-14, SOLUTION §7b). Kept
 * free of Spring/JPA so unit tests and future timesheet batch jobs run in memory.
 */
public final class ShiftScheduleResolver {

  private static final int MINUTES_PER_DAY = 24 * 60;
  private static final int MAX_MARGIN_MINUTES = 4 * 60;

  private ShiftScheduleResolver() {}

  /**
   * One shift assignment rule in memory.
   *
   * @param employeeId target employee (null for unit rule)
   * @param unitId target unit (null for employee rule)
   * @param shift assigned shift
   * @param fromDate inclusive start date
   * @param toDate inclusive end date, or {@code null} when open-ended
   */
  public record AssignmentRule(
      UUID employeeId, UUID unitId, ShiftSpec shift, LocalDate fromDate, LocalDate toDate) {

    /** Builds a unit-level rule. */
    public static AssignmentRule forUnit(
        UUID unitId, ShiftSpec shift, LocalDate fromDate, LocalDate toDate) {
      return new AssignmentRule(null, unitId, shift, fromDate, toDate);
    }

    /** Builds an employee-level rule. */
    public static AssignmentRule forEmployee(
        UUID employeeId, ShiftSpec shift, LocalDate fromDate, LocalDate toDate) {
      return new AssignmentRule(employeeId, null, shift, fromDate, toDate);
    }

    /** True when {@code date} lies in {@code [fromDate, toDate]}. */
    public boolean covers(LocalDate date) {
      return !date.isBefore(fromDate) && (toDate == null || !date.isAfter(toDate));
    }
  }

  /**
   * Resolves the effective shift of an employee on {@code date}: direct employee rule first, then
   * the nearest unit in {@code unitAncestryLeafFirst} (TASK-032 Q3).
   */
  public static Optional<ShiftSpec> resolveShift(
      UUID employeeId,
      List<UUID> unitAncestryLeafFirst,
      LocalDate date,
      List<AssignmentRule> rules) {
    for (AssignmentRule rule : rules) {
      if (employeeId.equals(rule.employeeId()) && rule.covers(date)) {
        return Optional.of(rule.shift());
      }
    }
    for (UUID unitId : unitAncestryLeafFirst) {
      for (AssignmentRule rule : rules) {
        if (unitId.equals(rule.unitId()) && rule.covers(date)) {
          return Optional.of(rule.shift());
        }
      }
    }
    return Optional.empty();
  }

  /**
   * Assigns a punch timestamp to the start date of the occurrence of {@code shift} whose window
   * contains {@code punch}. Adjacent daily windows never overlap: {@code margin = min(4h, gap/2)}.
   */
  public static Optional<LocalDate> resolveWorkDate(ShiftSpec shift, LocalDateTime punch) {
    LocalDate base = punch.toLocalDate();
    for (int offset = -1; offset <= 1; offset++) {
      LocalDate candidate = base.plusDays(offset);
      if (matchesOccurrence(shift, candidate, punch)) {
        return Optional.of(candidate);
      }
    }
    return Optional.empty();
  }

  /** Checks whether {@code punch} falls inside {@code shift} starting on {@code workDate}. */
  public static boolean matchesOccurrence(
      ShiftSpec shift, LocalDate workDate, LocalDateTime punch) {
    int duration = shift.durationMinutes();
    int gap = MINUTES_PER_DAY - duration;
    int margin = Math.min(MAX_MARGIN_MINUTES, gap / 2);
    LocalDateTime start = LocalDateTime.of(workDate, shift.startTime());
    LocalDateTime winStart = start.minusMinutes(margin);
    LocalDateTime winEnd = start.plusMinutes((long) duration + margin);
    if (punch.isBefore(winStart)) {
      return false;
    }
    boolean touchesAdjacentWindow = margin * 2 == gap;
    return touchesAdjacentWindow ? punch.isBefore(winEnd) : !punch.isAfter(winEnd);
  }
}
