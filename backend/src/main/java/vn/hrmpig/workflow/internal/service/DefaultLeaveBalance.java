package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.workflow.LeaveBalancePort;
import vn.hrmpig.workflow.internal.entity.LeaveBalance;
import vn.hrmpig.workflow.internal.repository.LeaveBalanceRepository;

/**
 * Fallback leave balance when the {@code leave} module is not loaded (e.g. isolated {@code
 * workflow} module tests): every employee has {@value #ALLOWANCE} days a year (BR-13).
 */
@Service
@ConditionalOnMissingBean(LeaveBalancePort.class)
class DefaultLeaveBalance implements LeaveBalancePort {

  static final String ALLOWANCE = "12.0";

  private final LeaveBalanceRepository balances;

  DefaultLeaveBalance(LeaveBalanceRepository balances) {
    this.balances = balances;
  }

  @Override
  @Transactional(readOnly = true)
  public BigDecimal remaining(UUID companyId, UUID employeeId, int year) {
    return balances
        .findByEmployeeIdAndYear(employeeId, year)
        .map(LeaveBalance::remaining)
        .orElse(new BigDecimal(ALLOWANCE));
  }

  @Override
  @Transactional
  public BigDecimal deduct(
      UUID groupId, UUID companyId, UUID employeeId, int year, BigDecimal days) {
    LeaveBalance balance =
        balances
            .findForUpdateByEmployeeIdAndYear(employeeId, year)
            .orElseGet(() ->
                balances.saveAndFlush(
                    new LeaveBalance(
                        groupId, companyId, employeeId, year, new BigDecimal(ALLOWANCE))));
    balance.use(days);
    return BigDecimal.ZERO; // this fallback has no carry-over
  }

  @Override
  @Transactional
  public void refund(
      UUID groupId,
      UUID companyId,
      UUID employeeId,
      int year,
      BigDecimal days,
      BigDecimal fromCarryOver) {
    balances.findForUpdateByEmployeeIdAndYear(employeeId, year).ifPresent(b -> b.giveBack(days));
  }
}
