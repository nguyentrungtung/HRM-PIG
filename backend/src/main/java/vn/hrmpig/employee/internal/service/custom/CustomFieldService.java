package vn.hrmpig.employee.internal.service.custom;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.employee.internal.dto.CustomFieldRequest;
import vn.hrmpig.employee.internal.dto.CustomFieldResponse;
import vn.hrmpig.employee.internal.entity.CustomField;
import vn.hrmpig.employee.internal.entity.CustomFieldType;
import vn.hrmpig.employee.internal.repository.CustomFieldRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.EmployeeErrorCode;
import vn.hrmpig.employee.internal.service.EmployeeGuard;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Custom fields a company adds to its employee records (US-03, BR-07, TASK-018 Q4): EMPLOYEES:VIEW
 * in the company to read them, EMPLOYEES:UPDATE to declare, change or hide them.
 */
@Service
public class CustomFieldService {

  /** Most active fields per company (Q4). */
  static final int MAX_FIELDS = 30;

  private final CustomFieldRepository fields;
  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final OrganizationFacade organization;
  private final CurrentTenant tenant;
  private final TransactionTemplate ownTransaction;

  CustomFieldService(
      CustomFieldRepository fields,
      EmployeeRepository employees,
      EmployeeGuard guard,
      OrganizationFacade organization,
      CurrentTenant tenant,
      PlatformTransactionManager transactionManager) {
    this.fields = fields;
    this.employees = employees;
    this.guard = guard;
    this.organization = organization;
    this.tenant = tenant;
    this.ownTransaction = new TransactionTemplate(transactionManager);
    this.ownTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  }

  /** Active fields of a company, in form order. */
  @Transactional(readOnly = true)
  public List<CustomFieldResponse> list(UUID companyId) {
    checkRight(companyId, Action.VIEW);
    return fields.findByCompanyIdAndActiveTrueOrderByPositionAscNameAsc(companyId).stream()
        .map(CustomFieldService::toResponse)
        .toList();
  }

  /** Active fields of the caller's own company, for "my profile" (FR-06): no role needed. */
  public List<CustomFieldResponse> mine() {
    UUID accountId = guard.caller().accountId();
    return tenant.callAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            ownTransaction.execute(status ->
                employees
                    .findByAccountId(accountId)
                    .map(e ->
                        fields
                            .findByCompanyIdAndActiveTrueOrderByPositionAscNameAsc(e.getCompanyId())
                            .stream()
                            .map(CustomFieldService::toResponse)
                            .toList())
                    .orElseThrow(() ->
                        new BusinessException(
                            EmployeeErrorCode.PROFILE_NOT_LINKED, "No record for this account"))));
  }

  /** Declares a field. */
  @Transactional
  public CustomFieldResponse add(CustomFieldRequest request) {
    checkRight(request.companyId(), Action.UPDATE);
    if (fields.countByCompanyIdAndActiveTrue(request.companyId()) >= MAX_FIELDS) {
      throw new BusinessException(
          EmployeeErrorCode.CUSTOM_FIELD, "A company has at most " + MAX_FIELDS + " fields");
    }
    checkOptions(request.type(), request.options());
    checkName(request.companyId(), request.name(), null);
    CustomField field =
        new CustomField(organization.groupId(), request.companyId(), request.type());
    define(field, request);
    return toResponse(save(field));
  }

  /** Changes name, options (only added), required flag and position; never the type. */
  @Transactional
  public CustomFieldResponse update(UUID id, CustomFieldRequest request) {
    CustomField field = active(id);
    checkRight(field.getCompanyId(), Action.UPDATE);
    if (!field.getCompanyId().equals(request.companyId()) || field.getType() != request.type()) {
      throw new BusinessException(
          EmployeeErrorCode.CUSTOM_FIELD, "The company and type of a field cannot change");
    }
    StaleEdits.check(request.version(), field.getVersion());
    checkOptions(request.type(), request.options());
    if (!new HashSet<>(request.options()).containsAll(field.getOptions())) {
      throw new BusinessException(
          EmployeeErrorCode.CUSTOM_FIELD, "Options already offered cannot be removed");
    }
    checkName(field.getCompanyId(), request.name(), id);
    define(field, request);
    return toResponse(save(field));
  }

  /** Hides a field; values already stored stay on the records. */
  @Transactional
  public void hide(UUID id) {
    CustomField field = active(id);
    checkRight(field.getCompanyId(), Action.UPDATE);
    field.hide();
    fields.save(field);
  }

  private CustomField active(UUID id) {
    return fields
        .findById(id)
        .filter(CustomField::isActive)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such field"));
  }

  private void checkRight(UUID companyId, Action action) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "No such company");
    }
    if (!guard.caller().can(companyId, Feature.EMPLOYEES, action)) {
      throw new BusinessException(CommonErrorCode.FORBIDDEN, "Missing EMPLOYEES:" + action);
    }
  }

  private static void checkOptions(CustomFieldType type, List<String> options) {
    boolean select = type == CustomFieldType.SELECT;
    if (select && options.isEmpty() || !select && !options.isEmpty()) {
      throw new BusinessException(
          EmployeeErrorCode.CUSTOM_FIELD, "Only a SELECT field has options, and at least one");
    }
    if (new HashSet<>(options).size() != options.size()) {
      throw new BusinessException(EmployeeErrorCode.CUSTOM_FIELD, "Options must be distinct");
    }
  }

  private void checkName(UUID companyId, String name, UUID self) {
    UUID other = self == null ? new UUID(0, 0) : self;
    if (fields.existsByCompanyIdAndActiveTrueAndNameIgnoreCaseAndIdNot(
        companyId, name.strip(), other)) {
      throw nameTaken();
    }
  }

  private static void define(CustomField field, CustomFieldRequest request) {
    field.define(request.name().strip(), request.options(), request.required(), request.position());
  }

  private CustomField save(CustomField field) {
    try {
      return fields.saveAndFlush(field);
    } catch (DataIntegrityViolationException e) {
      throw nameTaken();
    }
  }

  private static BusinessException nameTaken() {
    return new BusinessException(
        EmployeeErrorCode.CUSTOM_FIELD_EXISTS, "Another field of the company has this name");
  }

  static CustomFieldResponse toResponse(CustomField f) {
    return new CustomFieldResponse(
        f.getId(),
        f.getCompanyId(),
        f.getName(),
        f.getType(),
        f.getOptions(),
        f.isRequired(),
        f.getPosition(),
        f.getVersion());
  }
}
