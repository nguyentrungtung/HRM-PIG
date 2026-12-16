package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Resolves announcement audience scope (company vs unit subtree) and active recipients. */
@Component
class AnnouncementTargetResolver {

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  AnnouncementTargetResolver(
      OrganizationFacade organization, EmployeeFacade employees, Clock clock) {
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  ResolvedTarget resolve(UUID companyId, AnnouncementTargetType targetType, UUID targetUnitId) {
    if (targetType == AnnouncementTargetType.COMPANY) {
      if (targetUnitId != null) {
        throw new BusinessException(
            NotificationErrorCode.INVALID_TARGET_UNIT,
            "Company-wide announcement cannot specify a unit");
      }
      return new ResolvedTarget(organization.groupId(), null, null, recipients(companyId, null));
    }
    if (targetUnitId == null
        || !organization.unitCompanyId(targetUnitId).map(companyId::equals).orElse(false)) {
      throw new BusinessException(
          NotificationErrorCode.INVALID_TARGET_UNIT, "Target unit does not belong to this company");
    }
    String unitName = organization.unitNames(List.of(targetUnitId)).get(targetUnitId);
    Set<UUID> subtree = organization.unitSubtree(targetUnitId);
    return new ResolvedTarget(
        organization.groupId(), targetUnitId, unitName, recipients(companyId, subtree));
  }

  String authorName(UUID accountId, String fallbackEmail) {
    return employees
        .profileByAccount(accountId)
        .map(EmployeeProfile::fullName)
        .orElse(fallbackEmail);
  }

  boolean companyVisible(UUID companyId) {
    return organization.companyVisible(companyId);
  }

  private Set<UUID> recipients(UUID companyId, Set<UUID> unitSubtree) {
    LocalDate today = LocalDate.now(clock);
    Set<UUID> result = new LinkedHashSet<>();
    for (EmployeeSummary employee : employees.activeEmployees(companyId)) {
      if (!isActiveRecipient(employee, today)) {
        continue;
      }
      if (unitSubtree == null || unitSubtree.contains(employee.unitId())) {
        result.add(employee.accountId());
      }
    }
    return result;
  }

  private static boolean isActiveRecipient(EmployeeSummary employee, LocalDate today) {
    return employee.accountId() != null
        && employee.working()
        && (employee.leavingOn() == null || !employee.leavingOn().isBefore(today));
  }

  record ResolvedTarget(
      UUID groupId, UUID unitId, String unitName, Set<UUID> recipientAccountIds) {}
}
