package vn.hrmpig.employee;

import java.time.LocalDate;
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
 */
public record EmploymentSpan(
    UUID id,
    UUID unitId,
    UUID accountId,
    String code,
    String fullName,
    Gender gender,
    LocalDate hireDate,
    LocalDate leavingOn) {

  /** Whether {@code date} lies between the hire date and the last working day. */
  public boolean employedOn(LocalDate date) {
    return !date.isBefore(hireDate) && (leavingOn == null || !date.isAfter(leavingOn));
  }
}
