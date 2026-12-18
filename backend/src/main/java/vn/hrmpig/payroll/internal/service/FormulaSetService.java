package vn.hrmpig.payroll.internal.service;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.FormulaItemRequest;
import vn.hrmpig.payroll.internal.dto.FormulaItemResponse;
import vn.hrmpig.payroll.internal.dto.FormulaSetResponse;
import vn.hrmpig.payroll.internal.dto.FormulaSetSummaryResponse;
import vn.hrmpig.payroll.internal.dto.SaveFormulaSetRequest;
import vn.hrmpig.payroll.internal.dto.SystemVariableResponse;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.service.formula.FormulaItemSpec;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedFormulaSet;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedItem;
import vn.hrmpig.payroll.internal.service.formula.SystemVariables;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;

/** Manages versioned payroll formula sets (US-30, BR-26, ADR-0007). */
@Service
public class FormulaSetService {

  private static final String ENTITY_TYPE = "PAYROLL_FORMULA_SET";
  private static final TypeReference<List<FormulaItemResponse>> ITEMS_TYPE =
      new TypeReference<>() {};

  private final FormulaSetRepository repository;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final PayrollGuard guard;
  private final FormulaSetValidator validator;
  private final AuditFacade audit;
  private final JsonMapper json;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  FormulaSetService(
      FormulaSetRepository repository,
      OrganizationFacade organization,
      EmployeeFacade employees,
      PayrollGuard guard,
      FormulaSetValidator validator,
      AuditFacade audit,
      JsonMapper json) {
    this.repository = repository;
    this.organization = organization;
    this.employees = employees;
    this.guard = guard;
    this.validator = validator;
    this.audit = audit;
    this.json = json;
  }

  /** Lists allowed system variables for the Formula Editor. */
  @Transactional(readOnly = true)
  public List<SystemVariableResponse> listSystemVariables(UUID companyId) {
    guard.require(companyId, Action.VIEW);
    return SystemVariables.ALL.stream()
        .map(v ->
            new SystemVariableResponse(
                v.code(), v.label(), v.group(), v.valueKind(), v.description()))
        .toList();
  }

  /** Returns the currently active formula set version of {@code companyId}. */
  @Transactional(readOnly = true)
  public FormulaSetResponse getActive(UUID companyId) {
    guard.require(companyId, Action.VIEW);
    FormulaSet active =
        repository
            .findByCompanyIdAndActiveTrue(companyId)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.FORMULA_SET_NOT_FOUND,
                    "Company has no active payroll formula set"));
    return toResponse(active);
  }

  /** Returns one historical or active formula set version. */
  @Transactional(readOnly = true)
  public FormulaSetResponse getVersion(UUID companyId, UUID formulaSetId) {
    guard.require(companyId, Action.VIEW);
    FormulaSet set =
        repository
            .findByIdAndCompanyId(formulaSetId, companyId)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.FORMULA_SET_NOT_FOUND, "Formula set not found"));
    return toResponse(set);
  }

  /** Lists formula set versions newest first. */
  @Transactional(readOnly = true)
  public PageResponse<FormulaSetSummaryResponse> listVersions(UUID companyId, Pageable pageable) {
    guard.require(companyId, Action.VIEW);
    return PageResponse.from(
        repository
            .findByCompanyIdOrderByVersionNumberDesc(companyId, pageable)
            .map(set ->
                new FormulaSetSummaryResponse(
                    set.getId(),
                    set.getVersionNumber(),
                    set.isActive(),
                    set.getNote(),
                    set.getCreatedByName(),
                    set.getCreatedAt(),
                    readItems(set).size())));
  }

  /** Validates formulas and creates a new immutable active version (AC1, AC2, AC3). */
  @Transactional
  public FormulaSetResponse saveNewVersion(UUID companyId, SaveFormulaSetRequest request) {
    CallerAccess caller = guard.require(companyId, Action.UPDATE);
    List<FormulaItemSpec> specs = toSpecs(request.items());
    ValidatedFormulaSet validated = validator.validate(specs);
    return persistVersion(
        companyId,
        caller,
        request.expectedVersionNumber(),
        request.note(),
        validated.items(),
        List.of("versionNumber", "itemCount"));
  }

  /** Restores an older version by creating a new active version with its items. */
  @Transactional
  public FormulaSetResponse restoreVersion(UUID companyId, UUID formulaSetId) {
    CallerAccess caller = guard.require(companyId, Action.UPDATE);
    FormulaSet source =
        repository
            .findByIdAndCompanyId(formulaSetId, companyId)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.FORMULA_SET_NOT_FOUND, "Formula set not found"));
    List<FormulaItemSpec> specs =
        readItems(source).stream()
            .map(i ->
                new FormulaItemSpec(i.code(), i.name(), i.kind(), i.displayOrder(), i.expression()))
            .toList();
    ValidatedFormulaSet validated = validator.validate(specs);
    int currentMax = repository.maxVersionNumber(companyId);
    String note = "Khôi phục từ phiên bản " + source.getVersionNumber();
    return persistVersion(
        companyId,
        caller,
        currentMax == 0 ? null : currentMax,
        note,
        validated.items(),
        List.of("versionNumber", "restoredFromVersion", "itemCount"));
  }

  /** Internal helper used by dev seeding without caller checks. */
  FormulaSet seedVersion(
      UUID groupId, UUID companyId, String note, String byName, List<FormulaItemSpec> specs) {
    ValidatedFormulaSet validated = validator.validate(specs);
    List<FormulaItemResponse> items = toItemResponses(validated.items());
    FormulaSet set =
        new FormulaSet(groupId, companyId, 1, note, byName, json.writeValueAsString(items));
    return repository.saveAndFlush(set);
  }

  private FormulaSetResponse persistVersion(
      UUID companyId,
      CallerAccess caller,
      Integer expectedVersionNumber,
      String note,
      List<ValidatedItem> items,
      List<String> auditFields) {
    organization.lockCompany(companyId);
    FormulaSet current = repository.findByCompanyIdAndActiveTrue(companyId).orElse(null);
    Integer currentVersion = current == null ? null : current.getVersionNumber();
    if (!Objects.equals(expectedVersionNumber, currentVersion)) {
      throw new BusinessException(
          CommonErrorCode.CONFLICT,
          "Formula set was updated by another user; reload and try again");
    }
    if (current != null) {
      current.deactivate();
      repository.saveAndFlush(current);
    }
    int nextVersion = repository.maxVersionNumber(companyId) + 1;
    String actorName = actorName(caller);
    List<FormulaItemResponse> payload = toItemResponses(items);
    FormulaSet created =
        new FormulaSet(
            organization.groupId(),
            companyId,
            nextVersion,
            note == null || note.isBlank() ? null : note.strip(),
            actorName,
            json.writeValueAsString(payload));
    FormulaSet saved = repository.saveAndFlush(created);
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.CREATE,
            ENTITY_TYPE,
            saved.getId(),
            auditFields));
    return toResponse(saved);
  }

  private String actorName(CallerAccess caller) {
    return employees
        .profileByAccount(caller.accountId())
        .map(EmployeeProfile::fullName)
        .orElse(caller.email());
  }

  private static List<FormulaItemSpec> toSpecs(List<FormulaItemRequest> requests) {
    return requests.stream()
        .map(r ->
            new FormulaItemSpec(r.code(), r.name(), r.kind(), r.displayOrder(), r.expression()))
        .toList();
  }

  private static List<FormulaItemResponse> toItemResponses(List<ValidatedItem> items) {
    return items.stream()
        .map(i ->
            new FormulaItemResponse(
                i.code(), i.name(), i.kind(), i.displayOrder(), i.expression(), i.ast()))
        .toList();
  }

  private FormulaSetResponse toResponse(FormulaSet entity) {
    return new FormulaSetResponse(
        entity.getId(),
        entity.getCompanyId(),
        entity.getVersionNumber(),
        entity.isActive(),
        entity.getNote(),
        entity.getCreatedByName(),
        entity.getCreatedAt(),
        readItems(entity));
  }

  private List<FormulaItemResponse> readItems(FormulaSet entity) {
    return json.readValue(entity.getItemsJson(), ITEMS_TYPE);
  }
}
