package vn.hrmpig.leave.internal.service;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import vn.hrmpig.leave.LeaveFacade;
import vn.hrmpig.workflow.LeaveBalancePort;

/**
 * Connects {@link LeaveFacade} and workflow's {@link LeaveBalancePort} to {@link
 * LeaveBalanceService}, replacing TASK-028's temporary {@code DefaultLeaveBalance}.
 */
@Service
@Primary
class LeaveBalancePortAdapter implements LeaveBalancePort, LeaveFacade {

  private final LeaveBalanceService balances;

  LeaveBalancePortAdapter(LeaveBalanceService balances) {
    this.balances = balances;
  }

  @Override
  public BigDecimal remaining(UUID companyId, UUID employeeId, int year) {
    return balances.remaining(companyId, employeeId, year);
  }

  @Override
  public BigDecimal deduct(
      UUID groupId, UUID companyId, UUID employeeId, int year, BigDecimal days) {
    return balances.deduct(groupId, companyId, employeeId, year, days);
  }

  @Override
  public void refund(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      int year,
      BigDecimal days,
      BigDecimal fromCarryOver) {
    balances.refund(groupId, companyId, employeeId, year, days, fromCarryOver);
  }
}
