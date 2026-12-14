package vn.hrmpig.workflow.internal.service;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/**
 * Demo annual-leave requests (TASK-028, TASK-062): submits requests for the demo staff member
 * covering all four states — pending (waiting for manager), approved, rejected and cancelled.
 */
@Component
@DevSeedOnly
class RequestDevSeed implements DevSeedStep {

  private final RequestTypeRepository types;
  private final EmployeeFacade employees;
  private final RequestService requests;
  private final RequestDecisionService decisions;

  RequestDevSeed(
      RequestTypeRepository types,
      EmployeeFacade employees,
      RequestService requests,
      RequestDecisionService decisions) {
    this.types = types;
    this.employees = employees;
    this.requests = requests;
    this.decisions = decisions;
  }

  @Override
  public int order() {
    return 60;
  }

  @Override
  public void seed(DevSeedContext context) {
    LocalDate today = LocalDate.now();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      EmployeeProfile staff =
          employees
              .profile(context.accountHolder(company, DevSeedContext.STAFF_PREFIX))
              .orElseThrow();
      EmployeeProfile manager =
          employees
              .profile(context.accountHolder(company, DevSeedContext.MANAGER_PREFIX))
              .orElseThrow();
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
    }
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
