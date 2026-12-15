package vn.hrmpig.workflow.internal.service;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.text.HtmlSanitizer;
import vn.hrmpig.workflow.internal.dto.RequestTypeRequest;
import vn.hrmpig.workflow.internal.dto.RequestTypeResponse;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RouteStep;
import vn.hrmpig.workflow.internal.repository.RequestRepository;
import vn.hrmpig.workflow.internal.repository.RequestTypeRepository;

/** Request types of a company: list, define, activate, deactivate, delete (US-11, US-12). */
@Service
public class RequestTypeService {

  private static final UUID NO_ID = new UUID(0L, 0L);

  /** Templates first in BR-09 order, then HR types by name. */
  private static final Comparator<RequestType> ORDER =
      Comparator.comparingInt(RequestTypeService::templateRank)
          .thenComparing(RequestType::getName, String.CASE_INSENSITIVE_ORDER);

  private final RequestTypeRepository types;
  private final RequestRepository requests;
  private final RequestTypeRules rules;
  private final WorkflowGuard guard;
  private final OrganizationFacade organization;
  private final RequestTypeMapper mapper;

  RequestTypeService(
      RequestTypeRepository types,
      RequestRepository requests,
      RequestTypeRules rules,
      WorkflowGuard guard,
      OrganizationFacade organization,
      RequestTypeMapper mapper) {
    this.types = types;
    this.requests = requests;
    this.rules = rules;
    this.guard = guard;
    this.organization = organization;
    this.mapper = mapper;
  }

  /**
   * Types of a company. Configurers see all (optionally of one state); submitters see the active
   * ones only (AC2, AC11).
   *
   * @param companyId the company
   * @param status only this state, or {@code null} for all (configurers only)
   * @return the types, templates first
   */
  @Transactional(readOnly = true)
  public List<RequestTypeResponse> list(UUID companyId, RequestTypeStatus status) {
    visible(companyId);
    RequestTypeStatus shown;
    if (guard.canConfigure(companyId, Action.VIEW)) {
      shown = status;
    } else if (guard.canSubmit(companyId)) {
      shown = RequestTypeStatus.ACTIVE;
    } else {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to see request types");
    }
    return types.findByCompanyId(companyId).stream()
        .filter(t -> shown == null || t.getStatus() == shown)
        .sorted(ORDER)
        .map(mapper::toResponse)
        .toList();
  }

  /**
   * One type; submitters may read an active one.
   *
   * @param id type id
   * @return the type
   */
  @Transactional(readOnly = true)
  public RequestTypeResponse get(UUID id) {
    RequestType type = load(id);
    boolean readable =
        guard.canConfigure(type.getCompanyId(), Action.VIEW)
            || type.getStatus() == RequestTypeStatus.ACTIVE && guard.canSubmit(type.getCompanyId());
    if (!readable) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "No right to see this request type");
    }
    return mapper.toResponse(type);
  }

  /**
   * Creates an inactive type (AC2).
   *
   * @param companyId the company
   * @param request validated body
   * @return the new type
   */
  @Transactional
  public RequestTypeResponse create(UUID companyId, RequestTypeRequest request) {
    visible(companyId);
    guard.checkConfigure(companyId, Action.CREATE);
    String name = request.name().strip();
    checkName(companyId, name, NO_ID);
    List<RequestField> fields = rules.fields(request.fields(), List.of());
    List<RouteStep> steps = rules.steps(companyId, request.steps(), fields);
    RequestType type =
        new RequestType(organization.groupId(), companyId, null, RequestTypeStatus.INACTIVE);
    type.define(name, HtmlSanitizer.clean(request.description()), fields, steps);
    type.setMonthlyQuota(request.monthlyQuota());
    return mapper.toResponse(save(type));
  }

  /**
   * Replaces name, description, fields and route; applies to requests sent afterwards.
   *
   * @param id type id
   * @param request validated body with the version the editor saw
   * @return the type
   */
  @Transactional
  public RequestTypeResponse update(UUID id, RequestTypeRequest request) {
    RequestType type = loadForUpdate(id);
    guard.checkConfigure(type.getCompanyId(), Action.UPDATE);
    StaleEdits.check(request.version(), type.getVersion());
    String name = request.name().strip();
    checkName(type.getCompanyId(), name, id);
    List<RequestField> fields = rules.fields(request.fields(), type.getFields());
    List<RouteStep> steps = rules.steps(type.getCompanyId(), request.steps(), fields);
    if (type.getStatus() == RequestTypeStatus.ACTIVE && steps.isEmpty()) {
      throw routeRequired();
    }
    type.define(name, HtmlSanitizer.clean(request.description()), fields, steps);
    type.setMonthlyQuota(request.monthlyQuota());
    return mapper.toResponse(save(type));
  }

  /**
   * Employees may send requests of the type (AC2).
   *
   * @param id type id
   * @return the type
   */
  @Transactional
  public RequestTypeResponse activate(UUID id) {
    RequestType type = loadForUpdate(id);
    guard.checkConfigure(type.getCompanyId(), Action.UPDATE);
    if (type.getSteps().isEmpty()) {
      throw routeRequired();
    }
    type.setStatus(RequestTypeStatus.ACTIVE);
    return mapper.toResponse(save(type));
  }

  /**
   * Employees may no longer send requests of the type (AC3).
   *
   * @param id type id
   * @return the type
   */
  @Transactional
  public RequestTypeResponse deactivate(UUID id) {
    RequestType type = loadForUpdate(id);
    guard.checkConfigure(type.getCompanyId(), Action.UPDATE);
    type.setStatus(RequestTypeStatus.INACTIVE);
    return mapper.toResponse(save(type));
  }

  /**
   * Deletes a type HR defined. Templates can only be deactivated (AC3); so can a type with requests
   * (checked once requests exist, TASK-028).
   *
   * @param id type id
   */
  @Transactional
  public void delete(UUID id) {
    RequestType type = load(id);
    guard.checkConfigure(type.getCompanyId(), Action.DELETE);
    if (type.getTemplateCode() != null) {
      throw new BusinessException(
          WorkflowErrorCode.TEMPLATE_NOT_DELETABLE, "A template type can only be deactivated");
    }
    if (requests.existsByRequestTypeId(id)) {
      throw new BusinessException(
          WorkflowErrorCode.TYPE_IN_USE,
          "A request type that has requests can only be deactivated");
    }
    types.delete(type);
  }

  /** The type, for other services of the module (route preview); 404 when invisible. */
  RequestType load(UUID id) {
    return types.findById(id).orElseThrow(RequestTypeService::notFound);
  }

  /** The company's template type, for system-managed request submission. */
  RequestType loadTemplate(
      UUID companyId, vn.hrmpig.workflow.internal.entity.RequestTypeTemplate template) {
    return types
        .findByCompanyIdAndTemplateCode(companyId, template)
        .orElseThrow(RequestTypeService::notFound);
  }

  private RequestType loadForUpdate(UUID id) {
    return types.findForUpdateById(id).orElseThrow(RequestTypeService::notFound);
  }

  private void visible(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private void checkName(UUID companyId, String name, UUID exceptId) {
    if (types.existsByCompanyIdAndNameIgnoreCaseAndIdNot(companyId, name, exceptId)) {
      throw duplicateName();
    }
  }

  private RequestType save(RequestType type) {
    try {
      return types.saveAndFlush(type);
    } catch (DataIntegrityViolationException e) {
      String cause = String.valueOf(e.getMostSpecificCause().getMessage());
      if (cause.contains("uq_wf_request_type_name")) {
        throw duplicateName();
      }
      throw e;
    }
  }

  private static int templateRank(RequestType type) {
    return type.getTemplateCode() == null ? Integer.MAX_VALUE : type.getTemplateCode().ordinal();
  }

  private static BusinessException notFound() {
    return new BusinessException(CommonErrorCode.NOT_FOUND, "Request type not found");
  }

  private static BusinessException duplicateName() {
    return new BusinessException(
        WorkflowErrorCode.DUPLICATE_NAME, "Another request type of the company has this name");
  }

  private static BusinessException routeRequired() {
    return new BusinessException(
        WorkflowErrorCode.ROUTE_REQUIRED, "An active request type needs at least one step");
  }
}
