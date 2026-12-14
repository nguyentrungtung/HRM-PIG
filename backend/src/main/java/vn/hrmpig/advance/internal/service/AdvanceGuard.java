package vn.hrmpig.advance.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Authorization checks for {@code advance} scoped per company and data scope. */
@Component
class AdvanceGuard {

  private final CurrentAccess access;

  AdvanceGuard(CurrentAccess access) {
    this.access = access;
  }

  CallerAccess caller() {
    return access.get().orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  CallerAccess require(UUID companyId, Action action) {
    CallerAccess c = caller();
    if (!c.can(companyId, Feature.ADVANCES, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing ADVANCES:" + action);
    }
    return c;
  }

  boolean canView(CallerAccess caller, Advance advance, boolean isApprover) {
    if (advance.getSubmitterAccountId().equals(caller.accountId()) || isApprover) {
      return true;
    }
    return caller.can(advance.getCompanyId(), Feature.ADVANCES, Action.VIEW)
        && caller.reaches(
            advance.getCompanyId(), advance.getSubmitterUnitId(), advance.getSubmitterAccountId());
  }

  void checkView(CallerAccess caller, Advance advance, boolean isApprover) {
    if (!canView(caller, advance, isApprover)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to view this advance");
    }
  }

  void checkSubmitter(CallerAccess caller, Advance advance) {
    if (!advance.getSubmitterAccountId().equals(caller.accountId())) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Only the submitter may perform this action");
    }
  }
}
