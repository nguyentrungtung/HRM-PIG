package vn.hrmpig.advance.internal.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Locale;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;
import vn.hrmpig.advance.internal.entity.AdvanceSettlementLine;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.advance.internal.entity.PaymentMethod;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.advance.internal.repository.AdvanceSettlementLineRepository;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.workflow.WorkflowFacade;

/**
 * Demo advances (TASK-061): per company seeds one pending-disbursement, one overdue disbursed, and
 * one settled advance for the demo staff member.
 */
@Component
@DevSeedOnly
class AdvanceDevSeed implements DevSeedStep {

  private final AdvanceRepository advances;
  private final AdvanceSettlementLineRepository lines;
  private final EmployeeFacade employees;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final WorkflowFacade workflow;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AdvanceDevSeed(
      AdvanceRepository advances,
      AdvanceSettlementLineRepository lines,
      EmployeeFacade employees,
      IdentityFacade identity,
      OrganizationFacade orgs,
      WorkflowFacade workflow,
      Clock clock) {
    this.advances = advances;
    this.lines = lines;
    this.employees = employees;
    this.identity = identity;
    this.orgs = orgs;
    this.workflow = workflow;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 60;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = orgs.groupId();
    LocalDate today = clock.instant().atZone(AdvanceService.VN_ZONE).toLocalDate();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      UUID staffEmpId = context.accountHolder(company, DevSeedContext.STAFF_PREFIX);
      EmployeeProfile staff = employees.profile(staffEmpId).orElse(null);
      String hrEmail = DevSeedContext.accountEmail("hr", company);
      UUID hrAccountId = identity.accountIdByEmail(hrEmail).orElse(null);
      if (staff == null || staff.accountId() == null || hrAccountId == null) {
        continue;
      }
      seedOverdueDisbursed(groupId, companyId, staff, hrAccountId, today);
      seedPendingDisbursement(groupId, companyId, staff, today);
      seedSettled(groupId, companyId, staff, hrAccountId, today);
    }
  }

  private void seedPendingDisbursement(
      UUID groupId, UUID companyId, EmployeeProfile staff, LocalDate today) {
    Advance adv =
        createBase(
            groupId,
            companyId,
            staff,
            today,
            AdvanceCategory.STATIONERY,
            "Mua văn phòng phẩm tháng này",
            1_500_000L,
            AdvanceStatus.PENDING_DISBURSEMENT);
    advances.save(adv);
  }

  private void seedOverdueDisbursed(
      UUID groupId, UUID companyId, EmployeeProfile staff, UUID hrAccountId, LocalDate today) {
    Advance adv =
        createBase(
            groupId,
            companyId,
            staff,
            today,
            AdvanceCategory.SUPPLIES,
            "Mua đồ dùng phòng họp",
            2_000_000L,
            AdvanceStatus.PENDING_DISBURSEMENT);
    LocalDate disbursedDate = today.minusDays(20);
    adv.disburse(
        new Advance.Disbursement(
            2_000_000L,
            disbursedDate,
            PaymentMethod.BANK_TRANSFER,
            hrAccountId,
            "HR Demo",
            null,
            disbursedDate.plusDays(15)));
    advances.save(adv);
  }

  private void seedSettled(
      UUID groupId, UUID companyId, EmployeeProfile staff, UUID hrAccountId, LocalDate today) {
    Advance adv =
        createBase(
            groupId,
            companyId,
            staff,
            today,
            AdvanceCategory.EQUIPMENT,
            "Mua bàn phím và chuột văn phòng",
            2_500_000L,
            AdvanceStatus.PENDING_DISBURSEMENT);
    LocalDate disbursedDate = today.minusDays(10);
    adv.disburse(
        new Advance.Disbursement(
            2_500_000L,
            disbursedDate,
            PaymentMethod.CASH,
            hrAccountId,
            "HR Demo",
            null,
            disbursedDate.plusDays(15)));
    Instant now = Instant.now(clock);
    adv.submitSettlement(2_350_000L, 150_000L, now);
    adv.confirmSettlement(hrAccountId, "HR Demo", PaymentMethod.CASH, "Đã nhận hoàn", now);
    Advance saved = advances.save(adv);
    lines.save(
        new AdvanceSettlementLine(
            UUID.randomUUID(),
            saved.getId(),
            1,
            "Bộ bàn phím chuột Logitech",
            disbursedDate.plusDays(1),
            2_350_000L,
            null,
            null,
            "Hoá đơn bán lẻ"));
  }

  @SuppressWarnings("PMD.ExcessiveParameterList")
  private Advance createBase(
      UUID groupId,
      UUID companyId,
      EmployeeProfile staff,
      LocalDate today,
      AdvanceCategory category,
      String purpose,
      long amount,
      AdvanceStatus status) {
    var submitted =
        workflow.submitSystemRequest(
            companyId,
            staff.accountId(),
            "ADVANCE_PURCHASE",
            java.util.Map.of(
                "amount",
                String.valueOf(amount),
                "category",
                category.displayName(),
                "purpose",
                purpose));
    long seq = advances.nextSequence(companyId, today.getYear(), groupId);
    String code = String.format(Locale.ROOT, "TU-%d-%04d", today.getYear(), seq);
    return new Advance(
        groupId,
        companyId,
        code,
        submitted.requestId(),
        new Advance.Submitter(staff.id(), staff.accountId(), staff.unitId(), staff.fullName()),
        new Advance.RequestDetails(category, purpose, amount, today.plusDays(3), null),
        status);
  }
}
