package vn.hrmpig.onboarding.internal.service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.dto.AssigneeOptionsResponse;
import vn.hrmpig.onboarding.internal.dto.TemplateItemRequest;
import vn.hrmpig.onboarding.internal.dto.TemplateRequest;
import vn.hrmpig.onboarding.internal.dto.TemplateResponse;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistTemplate;
import vn.hrmpig.onboarding.internal.entity.TemplateItemSpec;
import vn.hrmpig.onboarding.internal.repository.ChecklistTemplateRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;

/** Manages company onboarding &amp; offboarding checklist templates (US-46, BR-37). */
@Service
public class OnboardingTemplateService {

  private final ChecklistTemplateRepository templates;
  private final OnboardingGuard guard;
  private final IdentityFacade identity;
  private final EmployeeFacade employees;
  private final OrganizationFacade orgs;
  private final TemplateResponseMapper mapper;

  OnboardingTemplateService(
      ChecklistTemplateRepository templates,
      OnboardingGuard guard,
      IdentityFacade identity,
      EmployeeFacade employees,
      OrganizationFacade orgs,
      TemplateResponseMapper mapper) {
    this.templates = templates;
    this.guard = guard;
    this.identity = identity;
    this.employees = employees;
    this.orgs = orgs;
    this.mapper = mapper;
  }

  /** Roles and working employees selectable as assignees in {@code companyId}. */
  @Transactional(readOnly = true)
  public AssigneeOptionsResponse assigneeOptions(UUID companyId) {
    guard.require(companyId, Action.VIEW);
    List<AssigneeOptionsResponse.RoleItem> roles =
        identity.companyRoles(companyId).stream()
            .map(r -> new AssigneeOptionsResponse.RoleItem(r.id(), r.name(), r.templateCode()))
            .toList();
    List<AssigneeOptionsResponse.EmployeeItem> active =
        employees.activeEmployees(companyId).stream()
            .map(e -> new AssigneeOptionsResponse.EmployeeItem(e.id(), e.code(), e.fullName()))
            .toList();
    return new AssigneeOptionsResponse(roles, active);
  }

  /** Lists templates of a company, optionally filtered by kind and active flag. */
  @Transactional(readOnly = true)
  public List<TemplateResponse> list(UUID companyId, ChecklistKind kind, boolean includeInactive) {
    guard.require(companyId, Action.VIEW);
    return mapper.mapAll(findTemplates(companyId, kind, includeInactive));
  }

  /** Returns one template (404 when unknown or belonging to another company). */
  @Transactional(readOnly = true)
  public TemplateResponse get(UUID id) {
    ChecklistTemplate template = find(id);
    guard.require(template.getCompanyId(), Action.VIEW);
    return mapper.mapAll(List.of(template)).getFirst();
  }

  /** Creates a new checklist template for {@code companyId}. */
  @Transactional
  public TemplateResponse create(UUID companyId, TemplateRequest request) {
    guard.require(companyId, Action.CREATE);
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_NOT_FOUND, "Company not found");
    }
    String name = request.name().strip();
    if (templates.existsByCompanyIdAndKindAndNameIgnoreCase(companyId, request.kind(), name)) {
      throw duplicateName();
    }
    List<TemplateItemSpec> specs = normalizeAndValidate(companyId, request);
    if (request.active() && request.isDefault()) {
      clearExistingDefault(companyId, request.kind(), null);
    }
    ChecklistTemplate template = new ChecklistTemplate(orgs.groupId(), companyId, request.kind());
    template.apply(
        name,
        blankToNull(request.description()),
        request.active(),
        request.isDefault(),
        request.assetReturnRoleId(),
        specs);
    return mapper.mapAll(List.of(saveChecked(template))).getFirst();
  }

  /** Updates an existing checklist template with optimistic lock checking. */
  @Transactional
  public TemplateResponse update(UUID id, TemplateRequest request) {
    ChecklistTemplate template = find(id);
    UUID companyId = template.getCompanyId();
    guard.require(companyId, Action.UPDATE);
    StaleEdits.check(request.version(), template.getVersion());
    if (request.kind() != template.getKind()) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_TEMPLATE_INVALID, "Template kind cannot change");
    }
    String name = request.name().strip();
    if (templates.existsByCompanyIdAndKindAndNameIgnoreCaseAndIdNot(
        companyId, template.getKind(), name, id)) {
      throw duplicateName();
    }
    List<TemplateItemSpec> specs = normalizeAndValidate(companyId, request);
    if (request.active() && request.isDefault()) {
      clearExistingDefault(companyId, template.getKind(), id);
    }
    template.apply(
        name,
        blankToNull(request.description()),
        request.active(),
        request.isDefault(),
        request.assetReturnRoleId(),
        specs);
    return mapper.mapAll(List.of(saveChecked(template))).getFirst();
  }

  private List<ChecklistTemplate> findTemplates(
      UUID companyId, ChecklistKind kind, boolean includeInactive) {
    if (kind != null) {
      return includeInactive
          ? templates.findByCompanyIdAndKindOrderByNameAsc(companyId, kind)
          : templates.findByCompanyIdAndKindAndActiveTrueOrderByNameAsc(companyId, kind);
    }
    return includeInactive
        ? templates.findByCompanyIdOrderByKindAscNameAsc(companyId)
        : templates.findByCompanyIdAndActiveTrueOrderByKindAscNameAsc(companyId);
  }

  private List<TemplateItemSpec> normalizeAndValidate(UUID companyId, TemplateRequest request) {
    if (request.kind() == ChecklistKind.OFFBOARDING
        && request.assetReturnRoleId() != null
        && !identity.roleExistsInCompany(companyId, request.assetReturnRoleId())) {
      throw new BusinessException(
          OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
          "Asset return role does not belong to this company");
    }
    List<TemplateItemSpec> specs =
        request.items().stream().map(OnboardingTemplateService::toSpec).toList();
    OnboardingRules.validateTemplateItems(specs);
    for (TemplateItemSpec spec : specs) {
      verifyAssigneeInCompany(companyId, spec);
    }
    return specs;
  }

  private void verifyAssigneeInCompany(UUID companyId, TemplateItemSpec spec) {
    if (spec.assigneeKind() == AssigneeKind.ROLE) {
      if (!identity.roleExistsInCompany(companyId, spec.assigneeRoleId())) {
        throw new BusinessException(
            OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
            "Assignee role does not belong to this company");
      }
      return;
    }
    employees
        .summary(spec.assigneeEmployeeId())
        .filter(s -> companyId.equals(s.companyId()) && s.working())
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_ASSIGNEE_REQUIRED,
                "Assignee employee must be an active employee of this company"));
  }

  private void clearExistingDefault(UUID companyId, ChecklistKind kind, UUID exceptId) {
    templates
        .findByCompanyIdAndKindAndIsDefaultTrueAndActiveTrue(companyId, kind)
        .filter(existing -> !Objects.equals(existing.getId(), exceptId))
        .ifPresent(existing -> {
          existing.clearDefault();
          templates.saveAndFlush(existing);
        });
  }

  private ChecklistTemplate saveChecked(ChecklistTemplate template) {
    try {
      return templates.saveAndFlush(template);
    } catch (DataIntegrityViolationException e) {
      throw duplicateName();
    }
  }

  private ChecklistTemplate find(UUID id) {
    return templates
        .findById(id)
        .orElseThrow(() ->
            new BusinessException(
                OnboardingErrorCode.ONBOARDING_TEMPLATE_NOT_FOUND, "Template not found"));
  }

  private static TemplateItemSpec toSpec(TemplateItemRequest item) {
    UUID itemId = item.id() == null ? UUID.randomUUID() : item.id();
    return new TemplateItemSpec(
        itemId,
        item.title().strip(),
        blankToNull(item.description()),
        item.assigneeKind(),
        item.assigneeRoleId(),
        item.assigneeEmployeeId(),
        item.dueOffsetDays());
  }

  private static BusinessException duplicateName() {
    return new BusinessException(
        OnboardingErrorCode.ONBOARDING_TEMPLATE_NAME_EXISTS,
        "Another template of this kind already has this name");
  }

  private static String blankToNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }
}
