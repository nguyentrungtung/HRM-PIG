package vn.hrmpig.employee.internal.service;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.employee.internal.dto.EmployeeSaved;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmployeeField;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.identity.Action;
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

  EmployeeService(
      EmployeeRepository employees,
      EmployeeGuard guard,
      EmployeeAuditor auditor,
      AccountLinker linker,
      EmployeeKeys keys) {
    this.employees = employees;
    this.guard = guard;
    this.auditor = auditor;
    this.linker = linker;
    this.keys = keys;
  }

  /**
   * Creates a working record with the next code of its company.
   *
   * @param request validated body
   * @return id, code and version of the new record
   */
  @Transactional
  public EmployeeSaved create(EmployeeRequest request) {
    guard.check(Action.CREATE, request.companyId(), request.unitId(), null);
    guard.checkUnit(request.companyId(), request.unitId());
    checkManager(request.companyId(), null, request.managerId());
    Employee employee =
        new Employee(keys.groupId(), request.companyId(), keys.nextCode(request.companyId()));
    Set<EmployeeField> fields = employee.apply(request, keys.nationalIdIndex(request.nationalId()));
    if (employee.getAccountId() == null) {
      linker.link(employee);
    }
    Employee saved = save(employee);
    linker.recheckAfterCommit(saved);
    auditor.record(AuditAction.CREATE, saved, fields);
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
    if (!employee.getCompanyId().equals(request.companyId())) {
      throw new BusinessException(
          EmployeeErrorCode.COMPANY_CHANGE, "Moving to another company is a transfer");
    }
    guard.check(Action.UPDATE, employee.getCompanyId(), request.unitId(), employee.getAccountId());
    guard.checkUnit(employee.getCompanyId(), request.unitId());
    guard.checkSeesSensitive(employee);
    if (!Objects.equals(employee.getManagerId(), request.managerId())) {
      checkManager(employee.getCompanyId(), id, request.managerId());
    }
    StaleEdits.check(request.version(), employee.getVersion());
    Set<EmployeeField> fields = employee.apply(request, keys.nationalIdIndex(request.nationalId()));
    if (employee.getAccountId() == null) {
      linker.link(employee);
    }
    Employee saved = save(employee);
    linker.recheckAfterCommit(saved);
    auditor.record(AuditAction.UPDATE, saved, fields);
    return EmployeeMapper.toSaved(saved);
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
