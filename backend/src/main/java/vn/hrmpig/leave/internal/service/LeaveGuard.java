package vn.hrmpig.leave.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Per-company authorization checks for leave policy and balances (TASK-032 Q4). */
@Component
class LeaveGuard {

  private final CurrentAccess currentAccess;

  LeaveGuard(CurrentAccess currentAccess) {
    this.currentAccess = currentAccess;
  }

  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  CallerAccess checkView(UUID companyId) {
    CallerAccess access = caller();
    if (!access.can(companyId, Feature.ATTENDANCE, Action.VIEW)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view leave data");
    }
    return access;
  }

  CallerAccess checkManage(UUID companyId) {
    CallerAccess access = caller();
    if (!access.can(companyId, Feature.ATTENDANCE, Action.UPDATE)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to configure leave data");
    }
    return access;
  }
}
