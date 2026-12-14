package vn.hrmpig.leave.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.leave.internal.dto.LeaveAdjustmentRequest;
import vn.hrmpig.leave.internal.entity.LeaveBalanceRecord;
import vn.hrmpig.leave.internal.repository.LeaveBalanceRecordRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo annual-leave balances for the current year (TASK-062): initializes {@code lv_balance} rows
 * for active demo employees and records one sample adjustment for the demo staff member.
 */
@Component
@DevSeedOnly
class LeaveDevSeed implements DevSeedStep {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final LeavePolicyService policies;
  private final LeaveBalanceService balanceService;
  private final LeaveBalanceRecordRepository balances;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final Clock clock;

  LeaveDevSeed(
      LeavePolicyService policies,
      LeaveBalanceService balanceService,
      LeaveBalanceRecordRepository balances,
      EmployeeFacade employees,
      OrganizationFacade organization,
      Clock clock) {
    this.policies = policies;
    this.balanceService = balanceService;
    this.balances = balances;
    this.employees = employees;
    this.organization = organization;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 35;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    int year = LocalDate.now(clock.withZone(VN_ZONE)).getYear();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      policies.specFor(companyId);
      Set<UUID> existing =
          balances.findByCompanyIdAndYear(companyId, year).stream()
              .map(LeaveBalanceRecord::getEmployeeId)
              .collect(Collectors.toSet());
      for (EmployeeSummary emp : employees.activeEmployees(companyId)) {
        if (!existing.contains(emp.id())) {
          balances.save(new LeaveBalanceRecord(groupId, companyId, emp.id(), year));
        }
      }
      UUID staffId = context.accountHolder(company, DevSeedContext.STAFF_PREFIX);
      balanceService.adjust(
          companyId,
          staffId,
          new LeaveAdjustmentRequest(year, new BigDecimal("5.0"), "Thưởng phép năm mẫu"));
    }
  }
}
