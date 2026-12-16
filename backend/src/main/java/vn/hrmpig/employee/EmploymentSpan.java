package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * An employee and the days they work for the company (TASK-036 AC20): from the hire date to the
 * last working day, when leaving is recorded.
 *
 * @param id employee id
 * @param unitId current unit
 * @param accountId linked account, or null
 * @param code employee code
 * @param fullName full name
 * @param gender gender
 * @param hireDate first working day
 * @param leavingOn last working day, or null while staying
 * @param units the units the employee belonged to over the range asked, oldest first (AC41)
 */
public record EmploymentSpan(
    UUID id,
    UUID unitId,
    UUID accountId,
    String code,
    String fullName,
    Gender gender,
    LocalDate hireDate,
    LocalDate leavingOn,
    List<UnitPeriod> units) {

  /**
   * The unit of the employee from {@code from} to {@code to} (null = open).
   *
   * @param unitId the unit
   * @param from first day
   * @param to last day, or null
   */
  public record UnitPeriod(UUID unitId, LocalDate from, LocalDate to) {

    /** Whether {@code date} lies in the period. */
    public boolean covers(LocalDate date) {
      return !date.isBefore(from) && (to == null || !date.isAfter(to));
    }
  }

  /** Copies the unit periods. */
  public EmploymentSpan {
    units = units == null ? List.of() : List.copyOf(units);
  }

  /** The unit on {@code date}: from the work history, else the current unit. */
  public UUID unitOn(LocalDate date) {
    return units.stream()
        .filter(p -> p.covers(date))
        .map(UnitPeriod::unitId)
        .findFirst()
        .orElse(unitId);
  }

  /** Whether {@code date} lies between the hire date and the last working day. */
  public boolean employedOn(LocalDate date) {
    return !date.isBefore(hireDate) && (leavingOn == null || !date.isAfter(leavingOn));
  }
}
