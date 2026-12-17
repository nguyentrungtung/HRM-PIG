package vn.hrmpig.payroll.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.DataScope.CompanyReach;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Per-company authorization checks for {@code payroll} (BR-01, BR-02). */
@Component
class PayrollGuard {

  private final CurrentAccess currentAccess;

  PayrollGuard(CurrentAccess currentAccess) {
    this.currentAccess = currentAccess;
  }

  CallerAccess caller() {
    return currentAccess
        .get()
        .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHENTICATED));
  }

  CallerAccess require(UUID companyId, Action action) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.PAYROLL, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing PAYROLL:" + action.name());
    }
    return caller;
  }

  /** Requires both {@code PAYROLL:<action>} and {@code SENSITIVE:VIEW} in {@code companyId}. */
  CallerAccess requireSensitive(UUID companyId, Action action) {
    CallerAccess caller = require(companyId, action);
    if (!caller.canViewSensitive(companyId)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing SENSITIVE:VIEW");
    }
    return caller;
  }

  /** Requires {@code PAYROLL:<action>}, {@code SENSITIVE:VIEW}, and company-wide data scope. */
  CallerAccess requireCompanySensitive(UUID companyId, Action action) {
    CallerAccess caller = requireSensitive(companyId, action);
    if (caller.systemAdmin() || caller.scope().wholeGroup()) {
      return caller;
    }
    CompanyReach reach = caller.scope().companies().get(companyId);
    if (reach == null || !reach.wholeCompany()) {
      throw new BusinessException(
          CommonErrorCode.FORBIDDEN, "Company-wide scope is required for payroll runs");
    }
    return caller;
  }

  void checkEmployeeReachable(CallerAccess caller, UUID companyId, EmployeeSummary employee) {
    if (!companyId.equals(employee.companyId())
        || !caller.reaches(companyId, employee.unitId(), employee.accountId())) {
      throw new BusinessException(
          PayrollErrorCode.EMPLOYEE_OUT_OF_SCOPE, "Employee lies outside caller data scope");
    }
  }
}
