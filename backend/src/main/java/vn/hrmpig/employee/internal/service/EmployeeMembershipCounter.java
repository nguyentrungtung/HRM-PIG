package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.UnitMembershipCounter;

/** A unit with working employees cannot be deleted (US-01 AC6). */
@Component
class EmployeeMembershipCounter implements UnitMembershipCounter {

  private final EmployeeRepository employees;
  private final AssignmentRepository assignments;

  EmployeeMembershipCounter(EmployeeRepository employees, AssignmentRepository assignments) {
    this.employees = employees;
    this.assignments = assignments;
  }

  /**
   * Working employees of the unit; when there are none, employees whose work history (TASK-018)
   * names it, which keeps the unit as a reference.
   */
  @Override
  public long countEmployees(UUID unitId) {
    long working = employees.countByUnitIdAndStatus(unitId, EmployeeStatus.ACTIVE);
    return working > 0 ? working : assignments.countEmployeesWithHistoryAt(unitId);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, Long> countActiveByUnits(Collection<UUID> unitIds, LocalDate onDate) {
    if (unitIds.isEmpty()) {
      return Map.of();
    }
    return employees.countActivePrimaryByUnits(unitIds, onDate).stream()
        .collect(
            Collectors.toMap(
                EmployeeRepository.UnitCount::getUnitId,
                EmployeeRepository.UnitCount::getEmployeeCount));
  }
}
