package vn.hrmpig.employee.internal.service.assignment;

import java.time.LocalDate;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Checks a new post of an employee: same company (TASK-018 Q1), reachable unit, valid manager. */
@Component
class PostRules {

  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final OrganizationFacade organization;

  PostRules(EmployeeRepository employees, EmployeeGuard guard, OrganizationFacade organization) {
    this.employees = employees;
    this.guard = guard;
    this.organization = organization;
  }

  /** The unit and manager belong to the employee's company and the caller reaches the unit. */
  void check(Employee employee, Assignment.Post post) {
    boolean sameCompany =
        organization
            .unitCompanyId(post.unitId())
            .filter(c -> c.equals(employee.getCompanyId()))
            .isPresent();
    if (!sameCompany) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT_COMPANY, "The unit must belong to the employee's company");
    }
    // no owner: "self" scope must not open other units as targets
    guard.check(Action.UPDATE, employee.getCompanyId(), post.unitId(), null);
    if (post.managerId() != null && !validManager(employee, post.managerId())) {
      throw new BusinessException(
          EmployeeErrorCode.INVALID_MANAGER,
          "The direct manager must be another working employee of the company");
    }
  }

  /** 422 when the last day is before the first. */
  static void checkEnd(LocalDate start, LocalDate end) {
    if (end != null && end.isBefore(start)) {
      throw new BusinessException(
          EmployeeErrorCode.ASSIGNMENT, "The last day cannot be before the first");
    }
  }

  private boolean validManager(Employee employee, UUID managerId) {
    return !managerId.equals(employee.getId())
        && employees
            .findById(managerId)
            .filter(m -> m.getCompanyId().equals(employee.getCompanyId()))
            .filter(m -> m.getStatus() == EmployeeStatus.ACTIVE)
            .isPresent();
  }
}
