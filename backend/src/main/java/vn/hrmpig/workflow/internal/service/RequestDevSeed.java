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
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/**
 * Demo annual-leave request (TASK-028): the demo staff member submits a 2-day request through
 * {@link RequestService#submitFor}, so it waits for the demo manager to approve.
 */
@Component
@DevSeedOnly
class RequestDevSeed implements DevSeedStep {

  private static final String STAFF_PREFIX = "nhanvien";

  private final RequestTypeRepository types;
  private final EmployeeFacade employees;
  private final RequestService requests;

  RequestDevSeed(
      RequestTypeRepository types, EmployeeFacade employees, RequestService requests) {
    this.types = types;
    this.employees = employees;
    this.requests = requests;
  }

  @Override
  public int order() {
    return 50;
  }

  @Override
  public void seed(DevSeedContext context) {
    LocalDate start = LocalDate.now().plusDays(7);
    String period = start + "/" + start.plusDays(1);
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      UUID staffId = context.accountHolder(company, STAFF_PREFIX);
      EmployeeProfile staff = employees.profile(staffId).orElseThrow();
      RequestType annual =
          types.findByCompanyId(companyId).stream()
              .filter(t -> t.getTemplateCode() == RequestTypeTemplate.ANNUAL_LEAVE)
              .findFirst()
              .orElseThrow();
      Map<UUID, String> values = new LinkedHashMap<>();
      for (RequestField field : annual.getFields()) {
        if ("period".equals(field.getSystemKey())) {
          values.put(field.getFieldId(), period);
        } else if ("days".equals(field.getSystemKey())) {
          values.put(field.getFieldId(), "2");
        } else if ("Lý do".equals(field.getLabel())) {
          values.put(field.getFieldId(), "Nghỉ phép năm");
        }
      }
      requests.submitFor(staff, companyId, new SubmitRequestRequest(annual.getId(), values));
    }
  }
}
