package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.employee.EmployeeHired;
import vn.hrmpig.employee.EmployeeLeavingCancelled;
import vn.hrmpig.employee.EmployeeLeavingRecorded;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.employee.internal.dto.EmployeeSaved;
import vn.hrmpig.employee.internal.dto.LeavingRequest;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.employee.internal.service.assignment.AssignmentService;
import vn.hrmpig.employee.internal.service.custom.CustomValues;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Creates and changes employee records (US-02 AC1, AC2, AC9). */
@Service
public class EmployeeService {

  private final EmployeeRepository employees;
  private final EmployeeGuard guard;
  private final EmployeeAuditor auditor;
  private final AccountLinker linker;
  private final EmployeeKeys keys;
  private final CustomValues customValues;
  private final AssignmentService assignments;
  private final IdentityFacade identity;
  private final ApplicationEventPublisher events;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  EmployeeService(
      EmployeeRepository employees,
      EmployeeGuard guard,
      EmployeeAuditor auditor,
      AccountLinker linker,
      EmployeeKeys keys,
      CustomValues customValues,
      AssignmentService assignments,
      IdentityFacade identity,
      ApplicationEventPublisher events) {
    this.employees = employees;
    this.guard = guard;
    this.auditor = auditor;
    this.linker = linker;
    this.keys = keys;
    this.customValues = customValues;
    this.assignments = assignments;
    this.identity = identity;
    this.events = events;
  }

  /**
   * Records (or moves) the last working day (BR-41, TASK-023 AC15): the record stays working until
   * that day ends; its login account is locked from the next day.
   *
   * @param id record id
   * @param request last working day and reason
   */
  @Transactional
  public void recordLeaving(UUID id, LeavingRequest request) {
    Employee employee = forLeaving(id);
    if (request.lastDay().isBefore(employee.getHireDate())) {
      throw new BusinessException(
          EmployeeErrorCode.LEAVING_INVALID, "The last working day is before the hire date");
    }
    employee.recordLeaving(request.lastDay(), request.reason().strip());
    Employee saved = save(employee);
    if (saved.getAccountId() != null) {
      identity.scheduleDeactivation(saved.getAccountId(), saved.getLeavingOn());
    }
    auditor.record(AuditAction.UPDATE, saved, Set.of(EmployeeField.LEAVING));
    events.publishEvent(
        new EmployeeLeavingRecorded(
            saved.getGroupId(),
            saved.getCompanyId(),
            saved.getId(),
            saved.getUnitId(),
            saved.getFullName(),
            saved.getLeavingOn(),
            saved.getLeavingReason()));
  }

  /**
   * Withdraws a recorded leaving before it takes effect (TASK-023 AC8).
   *
   * @param id record id
   */
  @Transactional
  public void cancelLeaving(UUID id) {
    Employee employee = forLeaving(id);
    if (employee.getLeavingOn() == null) {
      return;
    }
    employee.cancelLeaving();
    Employee saved = save(employee);
    if (saved.getAccountId() != null) {
      identity.scheduleDeactivation(saved.getAccountId(), null);
    }
    auditor.record(AuditAction.UPDATE, saved, Set.of(EmployeeField.LEAVING));
    events.publishEvent(
        new EmployeeLeavingCancelled(saved.getGroupId(), saved.getCompanyId(), saved.getId()));
  }

  /** The record, locked, when the caller may change it and the employee has not left (AC16). */
  private Employee forLeaving(UUID id) {
    Employee employee =
        employees
            .findLockedById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    guard.check(
        Action.UPDATE, employee.getCompanyId(), employee.getUnitId(), employee.getAccountId());
    if (employee.isPseudonymized()) {
      throw new BusinessException(
          EmployeeErrorCode.PSEUDONYMIZED, "Pseudonymized employee record cannot be modified");
    }
    if (employee.getStatus() != EmployeeStatus.ACTIVE) {
      throw new BusinessException(
          EmployeeErrorCode.LEAVING_NOT_CANCELLABLE, "The employee has already left");
    }
    return employee;
  }

  /**
   * Creates a working record with the next code of its company.
   *
   * @param request validated body
   * @return id, code and version of the new record
   */
  @Transactional
  public EmployeeSaved create(EmployeeRequest request) {
    return createRecord(request, true);
  }

  /**
   * Creates a record from an Excel import row: the file carries no custom fields, so required ones
   * are not checked (TASK-018 Q4).
   *
   * @param request validated row
   * @return id, code and version of the new record
   */
  @Transactional
  public EmployeeSaved createImported(EmployeeRequest request) {
    return createRecord(request, false);
  }

  private EmployeeSaved createRecord(EmployeeRequest request, boolean enforceRequired) {
    guard.check(Action.CREATE, request.companyId(), request.unitId(), null);
    guard.checkUnit(request.companyId(), request.unitId());
    checkManager(request.companyId(), null, request.managerId());
    Employee employee =
        new Employee(keys.groupId(), request.companyId(), keys.nextCode(request.companyId()));
    Set<EmployeeField> fields = employee.apply(request, keys.nationalIdIndex(request.nationalId()));
    Map<UUID, String> sent = request.customValues() == null ? Map.of() : request.customValues();
    if (employee.replaceCustomValues(
        customValues.check(request.companyId(), sent, Map.of(), enforceRequired))) {
      fields.add(EmployeeField.CUSTOM_VALUES);
    }
    if (employee.getAccountId() == null) {
      linker.link(employee);
    }
    Employee saved = save(employee);
    assignments.start(saved);
    linker.recheckAfterCommit(saved);
    auditor.record(AuditAction.CREATE, saved, fields);
    events.publishEvent(
        new EmployeeHired(
            saved.getGroupId(),
            saved.getCompanyId(),
            saved.getId(),
            saved.getUnitId(),
            saved.getFullName(),
            saved.getHireDate()));
    return EmployeeMapper.toSaved(saved);
  }

  /**
   * Changes a record; the audit log gets the names of the changed fields.
   *
   * @param id record id
   * @param request validated body with the version the editor saw
   * @return id, code and new version
   */
  @Transactional
  public EmployeeSaved update(UUID id, EmployeeRequest request) {
    Employee employee =
        employees
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "No such record"));
    guard.check(
        Action.UPDATE, employee.getCompanyId(), employee.getUnitId(), employee.getAccountId());
    if (employee.isPseudonymized()) {
      throw new BusinessException(
          EmployeeErrorCode.PSEUDONYMIZED, "Pseudonymized employee record cannot be modified");
    }
    if (!employee.getCompanyId().equals(request.companyId())) {
      throw new BusinessException(
          EmployeeErrorCode.COMPANY_CHANGE, "Moving to another company is a transfer");
    }
    guard.checkSeesSensitive(employee);
    StaleEdits.check(request.version(), employee.getVersion());
    checkSamePost(employee, request);
    LocalDate hiredBefore = employee.getHireDate();
    Map<String, String> values =
        customValues.check(
            employee.getCompanyId(), request.customValues(), employee.getCustomValues(), true);
    Set<EmployeeField> fields = employee.apply(request, keys.nationalIdIndex(request.nationalId()));
    if (employee.replaceCustomValues(values)) {
      fields.add(EmployeeField.CUSTOM_VALUES);
    }
    if (employee.getAccountId() == null) {
      linker.link(employee);
    }
    Employee saved = save(employee);
    if (!hiredBefore.equals(saved.getHireDate())) {
      assignments.followHireDate(saved);
    }
    linker.recheckAfterCommit(saved);
    auditor.record(AuditAction.UPDATE, saved, fields);
    return EmployeeMapper.toSaved(saved);
  }

  /** Unit, title and direct manager change only through a transfer (FR-05, TASK-018). */
  private static void checkSamePost(Employee employee, EmployeeRequest request) {
    boolean same =
        employee.getUnitId().equals(request.unitId())
            && employee.getJobTitle().equals(request.jobTitle().strip())
            && Objects.equals(employee.getManagerId(), request.managerId());
    if (!same) {
      throw new BusinessException(
          EmployeeErrorCode.TRANSFER_REQUIRED,
          "Unit, title and direct manager change through a transfer");
    }
  }

  /** 422 unless the manager is a working employee of the company other than the record itself. */
  private void checkManager(UUID companyId, UUID selfId, UUID managerId) {
    if (managerId == null) {
      return;
    }
    boolean valid =
        !managerId.equals(selfId)
            && employees
                .findById(managerId)
                .filter(m -> m.getCompanyId().equals(companyId))
                .filter(m -> m.getStatus() == EmployeeStatus.ACTIVE)
                .isPresent();
    if (!valid) {
      throw new BusinessException(
          EmployeeErrorCode.INVALID_MANAGER,
          "The direct manager must be another working employee of the company");
    }
  }

  private Employee save(Employee employee) {
    try {
      return employees.saveAndFlush(employee);
    } catch (DataIntegrityViolationException e) {
      throw translateConstraintViolation(e);
    }
  }

  private static RuntimeException translateConstraintViolation(DataIntegrityViolationException e) {
    String cause = String.valueOf(e.getMostSpecificCause().getMessage());
    if (cause.contains("uq_emp_employee_national_id")) {
      return new BusinessException(
          EmployeeErrorCode.NATIONAL_ID_EXISTS, "A working employee has this national id");
    }
    if (cause.contains("uq_emp_employee_account")) {
      return new BusinessException(
          EmployeeErrorCode.ACCOUNT_LINKED, "The account with this e-mail has another record");
    }
    if (cause.contains("uq_emp_employee_email")) {
      return new BusinessException(
          EmployeeErrorCode.EMAIL_EXISTS, "Another employee has this e-mail");
    }
    if (cause.contains("uq_emp_employee_attendance_code")) {
      return new BusinessException(
          EmployeeErrorCode.ATTENDANCE_CODE_EXISTS,
          "Another employee in this company has this attendance code");
    }
    return e;
  }
}
