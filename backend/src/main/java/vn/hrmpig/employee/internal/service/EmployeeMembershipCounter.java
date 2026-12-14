package vn.hrmpig.employee.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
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
}
