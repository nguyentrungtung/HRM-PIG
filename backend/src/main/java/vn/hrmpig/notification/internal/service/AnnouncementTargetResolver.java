package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Resolves announcement audience scope (company vs unit subtree) and active recipients. */
@Component
class AnnouncementTargetResolver {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final Clock clock;

  AnnouncementTargetResolver(
      OrganizationFacade organization, EmployeeFacade employees, Clock clock) {
    this.organization = organization;
    this.employees = employees;
    this.clock = clock;
  }

  ResolvedTarget resolve(
      UUID companyId, CallerAccess caller, AnnouncementTargetType targetType, UUID targetUnitId) {
    return targetType == AnnouncementTargetType.COMPANY
        ? resolveCompany(companyId, caller, targetUnitId)
        : resolveUnit(companyId, caller, targetUnitId);
  }

  private ResolvedTarget resolveCompany(UUID companyId, CallerAccess caller, UUID targetUnitId) {
    if (targetUnitId != null) {
      throw new BusinessException(
          NotificationErrorCode.INVALID_TARGET_UNIT,
          "Company-wide announcement cannot specify a unit");
    }
    if (!caller.reaches(companyId, null, null)) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "No right to publish company-wide announcements");
    }
    return new ResolvedTarget(organization.groupId(), null, null, recipients(companyId, null));
  }

  private ResolvedTarget resolveUnit(UUID companyId, CallerAccess caller, UUID targetUnitId) {
    if (targetUnitId == null
        || !organization.unitCompanyId(targetUnitId).map(companyId::equals).orElse(false)) {
      throw new BusinessException(
          NotificationErrorCode.INVALID_TARGET_UNIT, "Target unit does not belong to this company");
    }
    if (!caller.reaches(companyId, targetUnitId, null)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to publish to this unit");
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
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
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
