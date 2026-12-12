package vn.hrmpig.employee.internal.service;

import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.organization.OrganizationFacade;

/** Bridges employee routing facts into {@code document} without a reverse module dependency. */
@Component
class EmployeeScopeLookupImpl implements EmployeeScopeLookup {

  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;

  EmployeeScopeLookupImpl(EmployeeFacade employees, OrganizationFacade orgs) {
    this.employees = employees;
    this.orgs = orgs;
  }

  @Override
  public Optional<EmployeeScope> find(UUID employeeId) {
    UUID groupId = orgs.groupId();
    return employees
        .profile(employeeId)
        .flatMap(profile ->
            employees
                .summary(employeeId)
                .map(summary ->
                    new EmployeeScope(
                        profile.id(),
                        groupId,
                        profile.companyId(),
                        profile.unitId(),
                        profile.accountId(),
                        summary.code(),
                        summary.fullName())));
  }
}
