package vn.hrmpig.workflow.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.entity.Delegation;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.DelegationRepository;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/**
 * Demo annual-leave requests and upcoming approval delegation (TASK-028, TASK-030, TASK-062,
 * TASK-082): submits requests for the demo staff member covering all four states — pending (waiting
 * for manager), approved, rejected and cancelled — and seeds one upcoming active delegation from
 * the demo manager to HR without redirecting current pending requests.
 */
@Component
@DevSeedOnly
class RequestDevSeed implements DevSeedStep {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final String HR_PREFIX = "hr";
  private static final long DELEGATION_START_OFFSET_DAYS = 14L;
  private static final long DELEGATION_END_OFFSET_DAYS = 17L;

  private final RequestTypeRepository types;
  private final DelegationRepository delegations;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final RequestService requests;
  private final RequestDecisionService decisions;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RequestDevSeed(
      RequestTypeRepository types,
      DelegationRepository delegations,
      OrganizationFacade organization,
      EmployeeFacade employees,
      RequestService requests,
      RequestDecisionService decisions,
      Clock clock) {
    this.types = types;
    this.delegations = delegations;
    this.organization = organization;
    this.employees = employees;
    this.requests = requests;
    this.decisions = decisions;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 60;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      EmployeeProfile staff =
          employees
              .profile(context.accountHolder(company, DevSeedContext.STAFF_PREFIX))
              .orElse(null);
      EmployeeProfile manager =
          employees
              .profile(context.accountHolder(company, DevSeedContext.MANAGER_PREFIX))
              .orElse(null);
      if (staff == null
          || staff.accountId() == null
          || manager == null
          || manager.accountId() == null) {
        continue;
      }
      RequestType annual =
          types.findByCompanyId(companyId).stream()
              .filter(t -> t.getTemplateCode() == RequestTypeTemplate.ANNUAL_LEAVE)
              .findFirst()
              .orElseThrow();

      // 1. Pending (waiting for manager)
      submit(staff, companyId, annual, today.plusDays(2), 2, "Nghỉ phép năm");

      // 2. Approved
      RequestResponse approved =
          submit(staff, companyId, annual, today.plusDays(5), 1, "Nghỉ việc gia đình");
      decisions.approveBy(
          approved.id(), approved.version(), manager.accountId(), manager.fullName());

      // 3. Rejected
      RequestResponse rejected =
          submit(staff, companyId, annual, today.plusDays(7), 1, "Nghỉ thêm cuối tuần");
      decisions.rejectBy(
          rejected.id(),
          rejected.version(),
          manager.accountId(),
          manager.fullName(),
          "Cần hoàn thành công việc bàn giao trước");

      // 4. Cancelled by submitter
      RequestResponse cancelled =
          submit(staff, companyId, annual, today.plusDays(9), 1, "Thay đổi kế hoạch cá nhân");
      decisions.cancelBy(cancelled.id(), cancelled.version(), staff.accountId());

      EmployeeProfile hr =
          employees.profile(context.accountHolder(company, HR_PREFIX)).orElse(null);
      seedUpcomingDelegation(groupId, companyId, manager, hr, today);
    }
  }

  private void seedUpcomingDelegation(
      UUID groupId, UUID companyId, EmployeeProfile manager, EmployeeProfile hr, LocalDate today) {
    if (hr == null || hr.accountId() == null) {
      return;
    }
    LocalDate fromDate = today.plusDays(DELEGATION_START_OFFSET_DAYS);
    LocalDate toDate = today.plusDays(DELEGATION_END_OFFSET_DAYS);
    if (delegations.existsOverlap(companyId, manager.accountId(), fromDate, toDate)) {
      return;
    }
    delegations.save(
        new Delegation(
            groupId,
            companyId,
            new Delegation.Party(manager.accountId(), manager.id(), manager.fullName()),
            new Delegation.Party(hr.accountId(), hr.id(), hr.fullName()),
            fromDate,
            toDate));
  }

  private RequestResponse submit(
      EmployeeProfile staff,
      UUID companyId,
      RequestType annual,
      LocalDate start,
      int days,
      String reason) {
    String period = start + "/" + start.plusDays(days - 1L);
    Map<UUID, String> values = new LinkedHashMap<>();
    for (RequestField field : annual.getFields()) {
      if ("period".equals(field.getSystemKey())) {
        values.put(field.getFieldId(), period);
      } else if ("days".equals(field.getSystemKey())) {
        values.put(field.getFieldId(), Integer.toString(days));
      } else if ("Lý do".equals(field.getLabel())) {
        values.put(field.getFieldId(), reason);
      }
    }
    return requests.submitFor(staff, companyId, new SubmitRequestRequest(annual.getId(), values));
  }
}
