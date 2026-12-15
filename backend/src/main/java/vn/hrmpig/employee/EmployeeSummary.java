package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Facts of an employee record needed for leave calculation and shift assignment (TASK-032).
 *
 * @param id employee id
 * @param companyId company
 * @param unitId primary unit
 * @param code employee code (BR-04)
 * @param fullName full name
 * @param hireDate date hired (BR-07, used for seniority and monthly accrual)
 * @param accountId linked login account, or {@code null}
 * @param working whether currently active
 * @param leavingOn last working day once leaving is recorded, or {@code null} (TASK-036 Q10)
 */
public record EmployeeSummary(
    UUID id,
    UUID companyId,
    UUID unitId,
    String code,
    String fullName,
    LocalDate hireDate,
    UUID accountId,
    boolean working,
    LocalDate leavingOn) {}
