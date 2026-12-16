package vn.hrmpig.employee.internal.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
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
                        summary.fullName(),
                        !summary.working(),
                        summary.leavingOn())));
  }

  @Override
  public Map<UUID, EmployeeScope> findActiveByCompany(UUID companyId) {
    UUID groupId = orgs.groupId();
    return employees.activeEmployees(companyId).stream()
        .map(s ->
            new EmployeeScope(
                s.id(),
                groupId,
                s.companyId(),
                s.unitId(),
                s.accountId(),
                s.code(),
                s.fullName(),
                !s.working(),
                s.leavingOn()))
        .collect(Collectors.toMap(EmployeeScope::id, Function.identity(), (a, b) -> a));
  }

  @Override
  public Optional<UUID> findUnitIdByAccount(UUID companyId, UUID accountId) {
    return employees
        .profileByAccount(accountId)
        .filter(profile -> companyId.equals(profile.companyId()))
        .map(vn.hrmpig.employee.EmployeeProfile::unitId);
  }
}
