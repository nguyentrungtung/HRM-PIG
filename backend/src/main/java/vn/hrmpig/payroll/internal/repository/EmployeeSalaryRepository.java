package vn.hrmpig.payroll.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;

/** Effective-dated employee salary profiles of visible companies (RLS filtered). */
public interface EmployeeSalaryRepository extends JpaRepository<EmployeeSalary, UUID> {

  /** Lists up to 200 salary milestones of an employee newest effective date first. */
  List<EmployeeSalary> findTop200ByCompanyIdAndEmployeeIdOrderByEffectiveFromDesc(
      UUID companyId, UUID employeeId);

  /** Finds a salary record belonging to {@code companyId} and {@code employeeId}. */
  Optional<EmployeeSalary> findByIdAndCompanyIdAndEmployeeId(
      UUID id, UUID companyId, UUID employeeId);

  /** Finds the latest salary milestone effective on or before {@code asOf}. */
  Optional<EmployeeSalary>
      findFirstByCompanyIdAndEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
          UUID companyId, UUID employeeId, LocalDate asOf);

  /** Finds the exact salary milestone for {@code (companyId, employeeId, effectiveFrom)}. */
  Optional<EmployeeSalary> findByCompanyIdAndEmployeeIdAndEffectiveFrom(
      UUID companyId, UUID employeeId, LocalDate effectiveFrom);

  /**
   * Checks whether a milestone already exists for {@code (companyId, employeeId, effectiveFrom)}.
   */
  boolean existsByCompanyIdAndEmployeeIdAndEffectiveFrom(
      UUID companyId, UUID employeeId, LocalDate effectiveFrom);

  /** Checks whether another milestone uses {@code (companyId, employeeId, effectiveFrom)}. */
  boolean existsByCompanyIdAndEmployeeIdAndEffectiveFromAndIdNot(
      UUID companyId, UUID employeeId, LocalDate effectiveFrom, UUID id);

  /** Loads all salary milestones for the given employees in one query (opening import). */
  List<EmployeeSalary> findByCompanyIdAndEmployeeIdIn(UUID companyId, Collection<UUID> employeeIds);
}
