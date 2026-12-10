package vn.hrmpig.employee.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.UnitMembershipCounter;

/** A unit with working employees cannot be deleted (US-01 AC6). */
@Component
class EmployeeMembershipCounter implements UnitMembershipCounter {

  private final EmployeeRepository employees;

  EmployeeMembershipCounter(EmployeeRepository employees) {
    this.employees = employees;
  }

  @Override
  public long countEmployees(UUID unitId) {
    return employees.countByUnitIdAndStatus(unitId, EmployeeStatus.ACTIVE);
  }
}
