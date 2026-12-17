package vn.hrmpig.payroll.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryOverviewResponse;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryRequest;
import vn.hrmpig.payroll.internal.dto.EmployeeSalaryResponse;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.SalaryValues;
import vn.hrmpig.payroll.internal.repository.EmployeeSalaryRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/**
 * Manages effective-dated employee salary profiles with AES-256-GCM encryption at rest, {@code
 * SENSITIVE:VIEW} + data-scope enforcement, and audit logging (US-33, BR-03, BR-20).
 */
@Service
public class EmployeeSalaryService {

  static final String ENTITY_TYPE = "EMPLOYEE_SALARY";
  static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private static final List<String> SENSITIVE_FIELDS =
      List.of(
          "baseSalary",
          "insuranceSalary",
          "taxableAllowance",
          "nonTaxableAllowance",
          "allowanceDetail",
          "bankAccount");

  private final EmployeeSalaryRepository repository;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final PayrollGuard guard;
  private final AuditFacade audit;
  private final Clock clock;

  EmployeeSalaryService(
      EmployeeSalaryRepository repository,
      EmployeeFacade employees,
      OrganizationFacade organization,
      PayrollGuard guard,
      AuditFacade audit,
      Clock clock) {
    this.repository = repository;
    this.employees = employees;
    this.organization = organization;
    this.guard = guard;
    this.audit = audit;
    this.clock = clock;
  }

  /** Lists salary milestones and resolves the effective milestone at {@code asOf} (or today VN). */
  @Transactional
  public EmployeeSalaryOverviewResponse list(UUID companyId, UUID employeeId, LocalDate asOf) {
    CallerAccess caller = guard.requireSensitive(companyId, Action.VIEW);
    loadScopedEmployee(caller, companyId, employeeId);
    LocalDate lookupDate = asOf != null ? asOf : LocalDate.now(clock.withZone(VN_ZONE));
    List<EmployeeSalary> history =
        repository.findTop200ByCompanyIdAndEmployeeIdOrderByEffectiveFromDesc(
            companyId, employeeId);
    EmployeeSalary effective =
        repository
            .findFirstByCompanyIdAndEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                companyId, employeeId, lookupDate)
            .orElse(null);
    recordAudit(companyId, caller, AuditAction.VIEW_SENSITIVE, employeeId, SENSITIVE_FIELDS);
    return new EmployeeSalaryOverviewResponse(
        employeeId,
        lookupDate,
        effective == null ? null : toResponse(effective),
        history.stream().map(EmployeeSalaryService::toResponse).toList());
  }

  /** Creates a new effective-dated salary milestone; 409 if the date already exists. */
  @Transactional
  public EmployeeSalaryResponse create(
      UUID companyId, UUID employeeId, EmployeeSalaryRequest request) {
    CallerAccess caller = guard.requireSensitive(companyId, Action.CREATE);
    loadScopedEmployee(caller, companyId, employeeId);
    organization.lockCompany(companyId);
    if (repository.existsByCompanyIdAndEmployeeIdAndEffectiveFrom(
        companyId, employeeId, request.effectiveFrom())) {
      throw new BusinessException(
          PayrollErrorCode.SALARY_EFFECTIVE_DATE_EXISTS,
          "Salary milestone already exists for effective date " + request.effectiveFrom());
    }
    SalaryValues values = toValues(request);
    EmployeeSalary saved =
        saveChecked(
            new EmployeeSalary(organization.groupId(), companyId, employeeId, values),
            request.effectiveFrom());
    recordAudit(companyId, caller, AuditAction.CREATE, saved.getId(), createdFields(values));
    return toResponse(saved);
  }

  /** Updates an existing salary milestone with optimistic locking and audit logging. */
  @Transactional
  public EmployeeSalaryResponse update(
      UUID companyId, UUID employeeId, UUID salaryId, EmployeeSalaryRequest request) {
    CallerAccess caller = guard.requireSensitive(companyId, Action.UPDATE);
    loadScopedEmployee(caller, companyId, employeeId);
    organization.lockCompany(companyId);
    EmployeeSalary entity = findSalary(companyId, employeeId, salaryId);
    StaleEdits.check(request.version(), entity.getVersion());
    if (repository.existsByCompanyIdAndEmployeeIdAndEffectiveFromAndIdNot(
        companyId, employeeId, request.effectiveFrom(), salaryId)) {
      throw new BusinessException(
          PayrollErrorCode.SALARY_EFFECTIVE_DATE_EXISTS,
          "Another salary milestone already uses effective date " + request.effectiveFrom());
    }
    List<String> changed = entity.apply(toValues(request));
    EmployeeSalary saved = saveChecked(entity, request.effectiveFrom());
    recordAudit(
        companyId,
        caller,
        AuditAction.UPDATE,
        saved.getId(),
        changed.isEmpty() ? List.of("effectiveFrom") : changed);
    return toResponse(saved);
  }

  /** Deletes an existing salary milestone and logs {@code DELETE} in {@code audit_log}. */
  @Transactional
  public void delete(UUID companyId, UUID employeeId, UUID salaryId) {
    CallerAccess caller = guard.requireSensitive(companyId, Action.DELETE);
    loadScopedEmployee(caller, companyId, employeeId);
    EmployeeSalary entity = findSalary(companyId, employeeId, salaryId);
    repository.delete(entity);
    recordAudit(
        companyId,
        caller,
        AuditAction.DELETE,
        entity.getId(),
        List.of("effectiveFrom", "baseSalary"));
  }

  /** Internal lookup of the effective milestone on or before {@code asOf} without HTTP guard. */
  Optional<EmployeeSalary> findEffective(UUID companyId, UUID employeeId, LocalDate asOf) {
    return repository
        .findFirstByCompanyIdAndEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
            companyId, employeeId, asOf);
  }

  /** Internal seed helper without caller checks. */
  EmployeeSalary seedMilestone(UUID groupId, UUID companyId, UUID employeeId, SalaryValues values) {
    return repository
        .findByCompanyIdAndEmployeeIdAndEffectiveFrom(companyId, employeeId, values.effectiveFrom())
        .orElseGet(() ->
            repository.saveAndFlush(new EmployeeSalary(groupId, companyId, employeeId, values)));
  }

  private EmployeeSummary loadScopedEmployee(CallerAccess caller, UUID companyId, UUID employeeId) {
    EmployeeSummary emp =
        employees
            .summary(employeeId)
            .filter(e -> companyId.equals(e.companyId()))
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not found"));
    guard.checkEmployeeReachable(caller, companyId, emp);
    return emp;
  }

  private EmployeeSalary saveChecked(EmployeeSalary entity, LocalDate effectiveFrom) {
    try {
      return repository.saveAndFlush(entity);
    } catch (DataIntegrityViolationException ex) {
      throw new BusinessException(
          PayrollErrorCode.SALARY_EFFECTIVE_DATE_EXISTS,
          "Salary milestone already exists for effective date " + effectiveFrom);
    }
  }

  private EmployeeSalary findSalary(UUID companyId, UUID employeeId, UUID salaryId) {
    return repository
        .findByIdAndCompanyIdAndEmployeeId(salaryId, companyId, employeeId)
        .orElseThrow(() ->
            new BusinessException(
                PayrollErrorCode.SALARY_NOT_FOUND, "Employee salary record not found"));
  }

  private void recordAudit(
      UUID companyId, CallerAccess caller, AuditAction action, UUID entityId, List<String> fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            ENTITY_TYPE,
            entityId,
            fields));
  }

  private static SalaryValues toValues(EmployeeSalaryRequest req) {
    return new SalaryValues(
        req.effectiveFrom(),
        req.baseSalary(),
        req.insuranceSalary(),
        req.taxableAllowance() == null ? 0L : req.taxableAllowance(),
        req.nonTaxableAllowance() == null ? 0L : req.nonTaxableAllowance(),
        blankToNull(req.allowanceDetail()),
        req.dependentsCount() == null ? 0 : req.dependentsCount(),
        blankToNull(req.bankAccount()),
        blankToNull(req.bankName()),
        blankToNull(req.bankBranch()),
        blankToNull(req.note()));
  }

  private static List<String> createdFields(SalaryValues values) {
    java.util.ArrayList<String> fields =
        new java.util.ArrayList<>(
            List.of(
                "effectiveFrom",
                "baseSalary",
                "insuranceSalary",
                "taxableAllowance",
                "nonTaxableAllowance",
                "dependentsCount"));
    if (values.allowanceDetail() != null) {
      fields.add("allowanceDetail");
    }
    if (values.bankAccount() != null) {
      fields.add("bankAccount");
    }
    if (values.bankName() != null) {
      fields.add("bankName");
    }
    if (values.bankBranch() != null) {
      fields.add("bankBranch");
    }
    if (values.note() != null) {
      fields.add("note");
    }
    return List.copyOf(fields);
  }

  private static EmployeeSalaryResponse toResponse(EmployeeSalary e) {
    return new EmployeeSalaryResponse(
        e.getId(),
        e.getCompanyId(),
        e.getEmployeeId(),
        e.getEffectiveFrom(),
        e.getBaseSalary(),
        e.getInsuranceSalary(),
        e.getTaxableAllowance(),
        e.getNonTaxableAllowance(),
        e.getAllowanceDetail(),
        e.getDependentsCount(),
        e.getBankAccount(),
        e.getBankName(),
        e.getBankBranch(),
        e.getNote(),
        e.getVersion(),
        e.getCreatedAt(),
        e.getUpdatedAt());
  }

  private static String blankToNull(String text) {
    return text == null || text.isBlank() ? null : text.strip();
  }
}
