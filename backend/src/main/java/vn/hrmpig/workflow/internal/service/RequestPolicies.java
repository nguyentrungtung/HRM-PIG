package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.PeriodLockPort;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/** Enforces submitter eligibility, period locks and annual-leave balance (TASK-028). */
@Component
class RequestPolicies {

  private final EmployeeFacade employees;
  private final LeaveBalancePort leaveBalance;
  private final PeriodLockPort periodLock;

  RequestPolicies(
      EmployeeFacade employees, LeaveBalancePort leaveBalance, PeriodLockPort periodLock) {
    this.employees = employees;
    this.leaveBalance = leaveBalance;
    this.periodLock = periodLock;
  }

  EmployeeProfile loadSubmitter(UUID accountId, UUID companyId) {
    return employees
        .profileByAccount(accountId)
        .filter(EmployeeProfile::working)
        .filter(p -> p.companyId().equals(companyId))
        .orElseThrow(
            () ->
                new BusinessException(
                    WorkflowErrorCode.INVALID_EMPLOYEE,
                    "Not a working employee of the company"));
  }

  void checkPeriodOpen(UUID companyId, RequestRules.Parsed parsed) {
    if (parsed.from() != null && periodLock.locked(companyId, parsed.from(), parsed.to())) {
      throw new BusinessException(
          WorkflowErrorCode.PERIOD_LOCKED, "Kỳ công đã chốt, vui lòng liên hệ HR");
    }
  }

  BigDecimal checkLeaveBalance(
      UUID companyId,
      UUID employeeId,
      RequestType type,
      RequestRules.Parsed parsed,
      int leaveYear) {
    if (type.getTemplateCode() != RequestTypeTemplate.ANNUAL_LEAVE) {
      return null;
    }
    BigDecimal remaining = leaveBalance.remaining(companyId, employeeId, leaveYear);
    if (parsed.days() != null && remaining.compareTo(parsed.days()) < 0) {
      String text = remaining.stripTrailingZeros().toPlainString();
      throw new BusinessException(
          WorkflowErrorCode.LEAVE_EXCEEDED,
          "Còn " + text + " ngày phép",
          Map.of("remaining", remaining));
    }
    return remaining;
  }

  BigDecimal deductIfAnnualLeave(
      RequestType type,
      UUID companyId,
      UUID employeeId,
      RequestRules.Parsed parsed,
      int leaveYear,
      BigDecimal remaining) {
    if (type.getTemplateCode() == RequestTypeTemplate.ANNUAL_LEAVE && parsed.days() != null) {
      leaveBalance.deduct(type.getGroupId(), companyId, employeeId, leaveYear, parsed.days());
      return remaining.subtract(parsed.days());
    }
    return remaining;
  }
}
