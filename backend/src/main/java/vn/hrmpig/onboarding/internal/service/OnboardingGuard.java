package vn.hrmpig.onboarding.internal.service;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.Checklist;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;

/** Rights and assignee checks on onboarding templates and checklists (BR-02, BR-37). */
@Component
class OnboardingGuard {

  private final CurrentAccess access;
  private final IdentityFacade identity;
  private final EmployeeFacade employees;

  OnboardingGuard(CurrentAccess access, IdentityFacade identity, EmployeeFacade employees) {
    this.access = access;
    this.identity = identity;
    this.employees = employees;
  }

  CallerAccess caller() {
    return access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
  }

  CallerAccess require(UUID companyId, Action action) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.ONBOARDING, action)) {
      throw new AccessDeniedException("Missing ONBOARDING:" + action);
    }
    return caller;
  }

  boolean canUpdate(CallerAccess caller, UUID companyId) {
    return caller.can(companyId, Feature.ONBOARDING, Action.UPDATE);
  }

  boolean canViewChecklist(
      CallerAccess caller,
      Checklist checklist,
      List<ChecklistItem> items,
      EmployeeProfile subject) {
    UUID companyId = checklist.getCompanyId();
    if (caller.can(companyId, Feature.ONBOARDING, Action.UPDATE)) {
      return true;
    }
    if (caller.can(companyId, Feature.ONBOARDING, Action.VIEW)
        && subject != null
        && caller.reaches(companyId, subject.unitId(), subject.accountId())) {
      return true;
    }
    CallerAssignee assignee = callerAssignee(caller, companyId);
    return items.stream().anyMatch(item -> isAssignedTo(item, assignee));
  }

  CallerAccess requireCanCompleteItem(Checklist checklist, ChecklistItem item) {
    CallerAccess caller = caller();
    UUID companyId = checklist.getCompanyId();
    if (caller.can(companyId, Feature.ONBOARDING, Action.UPDATE)) {
      return caller;
    }
    if (caller.can(companyId, Feature.ONBOARDING, Action.VIEW)
        && isAssignedTo(item, callerAssignee(caller, companyId))) {
      return caller;
    }
    throw new AccessDeniedException("Only HR or the item assignee may complete this item");
  }

  CallerAssignee callerAssignee(CallerAccess caller, UUID companyId) {
    Optional<UUID> myEmployeeId =
        employees
            .profileByAccount(caller.accountId())
            .filter(p -> companyId.equals(p.companyId()))
            .map(EmployeeProfile::id);
    Set<UUID> myRoleIds = identity.callerRoleIds(caller.accountId(), companyId);
    return new CallerAssignee(myEmployeeId.orElse(null), myRoleIds);
  }

  boolean isAssignedTo(ChecklistItem item, CallerAssignee assignee) {
    if (item.getAssigneeKind() == AssigneeKind.EMPLOYEE) {
      return assignee.employeeId() != null
          && assignee.employeeId().equals(item.getAssigneeEmployeeId());
    }
    return item.getAssigneeRoleId() != null
        && assignee.roleIds().contains(item.getAssigneeRoleId());
  }

  record CallerAssignee(UUID employeeId, Set<UUID> roleIds) {}
}
