package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.ContractType;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.Gender;

/**
 * Minimal non-PII projections read by {@code employee} repositories for headcount reports (US-23).
 */
public final class HeadcountRows {

  private HeadcountRows() {}

  /** Minimal employee slice without encrypted PII columns. */
  public record EmployeeRow(
      UUID companyId,
      UUID id,
      UUID unitId,
      UUID accountId,
      LocalDate hireDate,
      LocalDate leavingOn) {
    /** Convenience 4-arg constructor for unit tests. */
    public EmployeeRow(UUID id, UUID unitId, LocalDate hireDate, LocalDate leavingOn) {
      this(null, id, unitId, null, hireDate, leavingOn);
    }
  }

  /** Minimal employee slice with non-PII attributes needed by the HR dashboard (US-48). */
  public record DashboardEmployeeRow(
      UUID companyId,
      UUID id,
      UUID unitId,
      UUID accountId,
      String code,
      String fullName,
      Gender gender,
      LocalDate dateOfBirth,
      LocalDate hireDate,
      LocalDate leavingOn,
      EmployeeStatus status) {}

  /** Minimal non-PII employee slice for employment-span queries (timesheets & payroll runs). */
  public record EmployeeSpanRow(
      UUID id,
      UUID unitId,
      UUID accountId,
      String code,
      String fullName,
      Gender gender,
      LocalDate hireDate,
      LocalDate leavingOn) {}

  /** Minimal primary assignment slice for period-end unit lookup. */
  public record AssignmentRow(
      UUID companyId, UUID employeeId, UUID unitId, LocalDate startDate, LocalDate endDate) {
    /** Convenience 4-arg constructor for unit tests. */
    public AssignmentRow(UUID employeeId, UUID unitId, LocalDate startDate, LocalDate endDate) {
      this(null, employeeId, unitId, startDate, endDate);
    }
  }

  /** Minimal contract slice for active breakdown and 30-day expiry counts. */
  public record ContractRow(
      UUID companyId,
      UUID employeeId,
      ContractType type,
      LocalDate startDate,
      LocalDate endDate,
      LocalDate terminatedOn) {
    /** Convenience 5-arg constructor for unit tests. */
    public ContractRow(
        UUID employeeId,
        ContractType type,
        LocalDate startDate,
        LocalDate endDate,
        LocalDate terminatedOn) {
      this(null, employeeId, type, startDate, endDate, terminatedOn);
    }
  }
}
