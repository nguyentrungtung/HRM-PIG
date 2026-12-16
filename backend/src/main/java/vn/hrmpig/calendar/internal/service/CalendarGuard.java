package vn.hrmpig.calendar.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Authorization checks for calendar operations (US-44, US-45, BR-36). */
@Component
class CalendarGuard {

  private final CurrentAccess currentAccess;
  private final OrganizationFacade organization;

  CalendarGuard(CurrentAccess currentAccess, OrganizationFacade organization) {
    this.currentAccess = currentAccess;
    this.organization = organization;
  }

  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  void checkCompanyView(UUID companyId) {
    CallerAccess access = caller();
    checkVisibleCompany(companyId);
    if (!access.can(companyId, Feature.CALENDAR, Action.VIEW)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing CALENDAR:VIEW");
    }
  }

  void checkManageCompanyEvent(UUID companyId, Action action) {
    CallerAccess access = caller();
    checkVisibleCompany(companyId);
    if (!access.can(companyId, Feature.CALENDAR, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing CALENDAR:" + action.name());
    }
  }

  boolean canManageCompanyEvents(CallerAccess access, UUID companyId) {
    return access.can(companyId, Feature.CALENDAR, Action.CREATE)
        || access.can(companyId, Feature.CALENDAR, Action.UPDATE)
        || access.can(companyId, Feature.CALENDAR, Action.DELETE);
  }

  private void checkVisibleCompany(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }
}
