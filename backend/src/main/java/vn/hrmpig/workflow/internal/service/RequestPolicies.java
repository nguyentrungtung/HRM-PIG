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
import vn.hrmpig.workflow.WorkdayCalendarPort;
import vn.hrmpig.workflow.WorkdayCalendarPort.Half;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/** Enforces submitter eligibility, period locks and annual-leave balance (TASK-028). */
@Component
class RequestPolicies {

  private final EmployeeFacade employees;
  private final LeaveBalancePort leaveBalance;
  private final PeriodLockPort periodLock;
  private final WorkdayCalendarPort calendar;

  RequestPolicies(
      EmployeeFacade employees,
      LeaveBalancePort leaveBalance,
      PeriodLockPort periodLock,
      WorkdayCalendarPort calendar) {
    this.employees = employees;
    this.leaveBalance = leaveBalance;
    this.periodLock = periodLock;
    this.calendar = calendar;
  }

  /**
   * When the request picks half days, counts its days from the employee's working sessions and
   * overrides what was typed (TASK-036 AC25); a range that covers no working session is refused.
   */
  RequestRules.Parsed countDaysBySession(
      UUID companyId, UUID employeeId, RequestType type, RequestRules.Parsed parsed) {
    if (!parsed.bySession()) {
      return parsed;
    }
    Half fromHalf = parsed.fromHalf() == null ? Half.MORNING : parsed.fromHalf();
    Half toHalf = parsed.toHalf() == null ? Half.AFTERNOON : parsed.toHalf();
    BigDecimal days =
        calendar.workingDays(companyId, employeeId, parsed.from(), fromHalf, parsed.to(), toHalf);
    if (days.signum() <= 0) {
      throw FieldValueFormats.invalid(
          "Từ buổi", "The chosen days and halves cover no working session");
    }
    return RequestRules.withDays(parsed, type.getFields(), days);
  }

  EmployeeProfile loadSubmitter(UUID accountId, UUID companyId) {
    return employees
        .profileByAccount(accountId)
        .filter(EmployeeProfile::working)
        .filter(p -> p.companyId().equals(companyId))
        .orElseThrow(() ->
            new BusinessException(
                WorkflowErrorCode.INVALID_EMPLOYEE, "Not a working employee of the company"));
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

  /** Takes an approved-on-submit annual leave off the balance and remembers the split. */
  BigDecimal deductIfAnnualLeave(
      Request request, RequestRules.Parsed parsed, int leaveYear, BigDecimal remaining) {
    if (request.getTemplateCode() == RequestTypeTemplate.ANNUAL_LEAVE && parsed.days() != null) {
      request.tookLeave(
          leaveBalance.deduct(
              request.getGroupId(),
              request.getCompanyId(),
              request.getSubmitterEmployeeId(),
              leaveYear,
              parsed.days()));
      return remaining.subtract(parsed.days());
    }
    return remaining;
  }
}
