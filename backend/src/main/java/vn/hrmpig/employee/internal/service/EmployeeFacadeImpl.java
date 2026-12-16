package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.organization.UnitHeadDirectory;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Public answers of the employee module (TASK-026) and the unit-head check for organization. */
@Service
class EmployeeFacadeImpl implements EmployeeFacade, UnitHeadDirectory {

  private final EmployeeRepository employees;
  private final AssignmentRepository assignments;

  EmployeeFacadeImpl(EmployeeRepository employees, AssignmentRepository assignments) {
    this.employees = employees;
    this.assignments = assignments;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<EmployeeProfile> profile(UUID employeeId) {
    return employees.findById(employeeId).map(EmployeeFacadeImpl::toProfile);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<EmployeeProfile> profileByAccount(UUID accountId) {
    return employees.findByAccountId(accountId).map(EmployeeFacadeImpl::toProfile);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<EmployeeSummary> summary(UUID employeeId) {
    return employees.findById(employeeId).map(EmployeeFacadeImpl::toSummary);
  }

  @Override
  @Transactional(readOnly = true)
  public List<EmployeeSummary> activeEmployees(UUID companyId) {
    return employees
        .findByCompanyIdAndStatusOrderByCodeAsc(companyId, EmployeeStatus.ACTIVE)
        .stream()
        .map(EmployeeFacadeImpl::toSummary)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<EmploymentSpan> employedBetween(UUID companyId, LocalDate from, LocalDate to) {
    Map<UUID, List<EmploymentSpan.UnitPeriod>> history =
        assignments.findPrimariesBetween(companyId, from, to).stream()
            .collect(
                Collectors.groupingBy(
                    Assignment::getEmployeeId,
                    Collectors.mapping(
                        a ->
                            new EmploymentSpan.UnitPeriod(
                                a.getUnitId(), a.getStartDate(), a.getEndDate()),
                        Collectors.toList())));
    return employees.findEmployedBetween(companyId, from, to).stream()
        .map(e ->
            new EmploymentSpan(
                e.getId(),
                e.getUnitId(),
                e.getAccountId(),
                e.getCode(),
                e.getFullName(),
                e.getGender(),
                e.getHireDate(),
                e.getLeavingOn(),
                history.getOrDefault(e.getId(), List.of())))
        .toList();
  }

  @Override
  @Transactional
  public void linkAttendanceCode(UUID companyId, UUID employeeId, String attendanceCode) {
    String code = attendanceCode.strip();
    Employee employee =
        employees
            .findById(employeeId)
            .filter(e -> e.getCompanyId().equals(companyId))
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    if (code.equalsIgnoreCase(employee.getAttendanceCode())) {
      return;
    }
    if (!employees
        .findTakenAttendanceCodes(companyId, List.of(code.toLowerCase(Locale.ROOT)))
        .isEmpty()) {
      throw new BusinessException(EmployeeErrorCode.ATTENDANCE_CODE_EXISTS);
    }
    employee.assignAttendanceCode(code);
    employees.saveAndFlush(employee);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<String, UUID> attendanceCodeMap(UUID companyId) {
    Map<String, UUID> map = new java.util.LinkedHashMap<>();
    List<Employee> active =
        employees.findByCompanyIdAndStatusOrderByCodeAsc(companyId, EmployeeStatus.ACTIVE);
    for (Employee e : active) {
      String key =
          e.getAttendanceCode() != null && !e.getAttendanceCode().isBlank()
              ? e.getAttendanceCode().strip().toLowerCase(java.util.Locale.ROOT)
              : e.getCode().strip().toLowerCase(java.util.Locale.ROOT);
      map.putIfAbsent(key, e.getId());
    }
    return map;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean mayHead(UUID companyId, UUID employeeId) {
    return employees
        .findById(employeeId)
        .filter(e -> e.getCompanyId().equals(companyId))
        .filter(e -> e.getStatus() == EmployeeStatus.ACTIVE)
        .isPresent();
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> names(Collection<UUID> employeeIds) {
    if (employeeIds.isEmpty()) {
      return Map.of();
    }
    return employees.findAllById(employeeIds).stream()
        .collect(Collectors.toMap(Employee::getId, Employee::getFullName));
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, String> activeNames(Collection<UUID> employeeIds, LocalDate onDate) {
    if (employeeIds.isEmpty()) {
      return Map.of();
    }
    return employees.findActiveNamesByIdsOnDate(employeeIds, onDate).stream()
        .collect(
            Collectors.toMap(
                EmployeeRepository.IdName::getId, EmployeeRepository.IdName::getFullName));
  }

  private static EmployeeProfile toProfile(Employee e) {
    return new EmployeeProfile(
        e.getId(),
        e.getCompanyId(),
        e.getUnitId(),
        e.getFullName(),
        e.getAccountId(),
        e.getManagerId(),
        e.getStatus() == EmployeeStatus.ACTIVE);
  }

  private static EmployeeSummary toSummary(Employee e) {
    return new EmployeeSummary(
        e.getId(),
        e.getCompanyId(),
        e.getUnitId(),
        e.getCode(),
        e.getFullName(),
        e.getHireDate(),
        e.getAccountId(),
        e.getStatus() == EmployeeStatus.ACTIVE,
        e.getLeavingOn());
  }
}
