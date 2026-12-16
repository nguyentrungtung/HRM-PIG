package vn.hrmpig.notification.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Authorization checks for notifications and internal announcements (US-17). */
@Component
class NotificationGuard {

  private final CurrentAccess currentAccess;

  NotificationGuard(CurrentAccess currentAccess) {
    this.currentAccess = currentAccess;
  }

  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  boolean canCreateAnnouncement(UUID companyId) {
    return caller().can(companyId, Feature.ANNOUNCEMENTS, Action.CREATE);
  }

  void checkCreateAnnouncement(UUID companyId) {
    if (!canCreateAnnouncement(companyId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to publish announcements");
    }
  }
}
