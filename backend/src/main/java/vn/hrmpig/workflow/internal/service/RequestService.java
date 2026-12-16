package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.workflow.RequestSubmitted;
import vn.hrmpig.workflow.internal.dto.RequestResponse;
import vn.hrmpig.workflow.internal.dto.SubmitRequestRequest;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;
import vn.hrmpig.workflow.internal.repository.RequestRepository;

/** Sends requests (US-13): validates values, checks leave/period locks, freezes route. */
@Service
public class RequestService {

  private final RequestTypeService types;
  private final RequestRepository requests;
  private final RequestRouteFreezer routeFreezer;
  private final RequestPolicies policies;
  private final WorkflowGuard guard;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  RequestService(
      RequestTypeService types,
      RequestRepository requests,
      RequestRouteFreezer routeFreezer,
      RequestPolicies policies,
      WorkflowGuard guard,
      ApplicationEventPublisher events,
      Clock clock) {
    this.types = types;
    this.requests = requests;
    this.routeFreezer = routeFreezer;
    this.policies = policies;
    this.guard = guard;
    this.events = events;
    this.clock = clock;
  }

  /**
   * Sends a request in {@code companyId} as the logged-in employee.
   *
   * @param companyId target company
   * @param body request type and field values
   * @return the saved request with its frozen route
   */
  @Transactional
  public RequestResponse submit(UUID companyId, SubmitRequestRequest body) {
    guard.checkSubmit(companyId);
    CallerAccess caller = guard.caller();
    EmployeeProfile submitter = policies.loadSubmitter(caller.accountId(), companyId);
    RequestType type = loadActiveType(companyId, body.requestTypeId());
    if (type.getTemplateCode() != null && type.getTemplateCode().systemOnly()) {
      throw new BusinessException(
          WorkflowErrorCode.SYSTEM_MANAGED_TYPE,
          "Use the dedicated module to submit this request type");
    }
    return submitFor(submitter, companyId, body);
  }

  /**
   * Submits a system-managed template request on behalf of {@code submitterAccountId} (ADR-0022).
   */
  @Transactional
  public RequestResponse submitForSystem(
      UUID companyId,
      UUID submitterAccountId,
      RequestTypeTemplate template,
      Map<String, String> bySystemKey) {
    EmployeeProfile submitter = policies.loadSubmitter(submitterAccountId, companyId);
    RequestType type = types.loadTemplate(companyId, template);
    if (type.getStatus() != RequestTypeStatus.ACTIVE) {
      throw new BusinessException(WorkflowErrorCode.TYPE_INACTIVE, "Request type is inactive");
    }
    Map<UUID, String> values = new HashMap<>();
    if (bySystemKey != null) {
      for (RequestField field : type.getFields()) {
        if (field.getSystemKey() != null && bySystemKey.containsKey(field.getSystemKey())) {
          values.put(field.getFieldId(), bySystemKey.get(field.getSystemKey()));
        }
      }
    }
    return submitFor(submitter, companyId, new SubmitRequestRequest(type.getId(), values));
  }

  /** Submits a request on behalf of {@code submitter}; also used by demo seeding. */
  @Transactional
  public RequestResponse submitFor(
      EmployeeProfile submitter, UUID companyId, SubmitRequestRequest body) {
    RequestType type = loadActiveType(companyId, body.requestTypeId());
    RequestRules.Parsed parsed =
        policies.countDaysBySession(
            companyId, submitter.id(), type, RequestRules.parse(type.getFields(), body.values()));
    policies.checkPeriodOpen(companyId, parsed);

    Instant now = clock.instant();
    int leaveYear = leaveYear(parsed, now);
    BigDecimal remaining =
        policies.checkLeaveBalance(companyId, submitter.id(), type, parsed, leaveYear);
    RequestRouteFreezer.FrozenRoute frozen = routeFreezer.freeze(type, submitter, parsed.byField());

    Request entity =
        new Request(
            type.getGroupId(),
            companyId,
            type,
            new Request.Submitter(
                submitter.id(), submitter.accountId(), submitter.unitId(), submitter.fullName()),
            now);
    entity.fill(parsed.values(), parsed.from(), parsed.to(), parsed.days());
    entity.route(frozen.steps(), frozen.approvers());
    if (frozen.firstOpenStep() == null) {
      entity.moveTo(RequestStatus.APPROVED, now);
      remaining = policies.deductIfAnnualLeave(entity, parsed, leaveYear, remaining);
    } else {
      entity.waitAt(frozen.firstOpenStep());
    }
    countAgainstQuota(entity, type, submitter.id(), parsed.from());

    Request saved = requests.saveAndFlush(entity);
    events.publishEvent(
        new RequestSubmitted(saved.getId(), companyId, frozen.firstApproverAccounts()));
    return RequestMapper.toResponse(saved, remaining);
  }

  /** Tags the request with its place in the month when the type has a quota (AC16, Q4). */
  private void countAgainstQuota(
      Request entity, RequestType type, UUID employeeId, LocalDate from) {
    Integer quota = type.getMonthlyQuota();
    if (quota == null || from == null) {
      return;
    }
    YearMonth month = YearMonth.from(from);
    long before =
        requests.countTowardsQuota(type.getId(), employeeId, month.atDay(1), month.atEndOfMonth());
    entity.countAgainstQuota((int) before + 1, quota);
  }

  private RequestType loadActiveType(UUID companyId, UUID typeId) {
    RequestType type = types.load(typeId);
    if (!type.getCompanyId().equals(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Request type not found");
    }
    if (type.getStatus() != RequestTypeStatus.ACTIVE) {
      throw new BusinessException(WorkflowErrorCode.TYPE_INACTIVE, "Request type is inactive");
    }
    return type;
  }

  private int leaveYear(RequestRules.Parsed parsed, Instant now) {
    return parsed.from() != null
        ? parsed.from().getYear()
        : LocalDate.ofInstant(now, clock.getZone()).getYear();
  }
}
