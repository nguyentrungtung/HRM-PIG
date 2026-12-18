package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.employee.BirthdayItem;
import vn.hrmpig.employee.CompanyHeadcountStats;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.employee.UnitHeadcountStats;
import vn.hrmpig.employee.internal.entity.Assignment;
import vn.hrmpig.employee.internal.entity.Employee;
import vn.hrmpig.employee.internal.entity.EmploymentContract;
import vn.hrmpig.employee.internal.repository.AssignmentRepository;
import vn.hrmpig.employee.internal.repository.ContractRepository;
import vn.hrmpig.employee.internal.repository.EmployeeRepository;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Public answers of the employee module (TASK-026, TASK-025). */
@Service
class EmployeeFacadeImpl implements EmployeeFacade {

  private final EmployeeRepository employees;
  private final AssignmentRepository assignments;
  private final ContractRepository contracts;
  private final EmployeeReportingQueryService reporting;

  EmployeeFacadeImpl(
      EmployeeRepository employees,
      AssignmentRepository assignments,
      ContractRepository contracts,
      EmployeeReportingQueryService reporting) {
    this.employees = employees;
    this.assignments = assignments;
    this.contracts = contracts;
    this.reporting = reporting;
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
  public List<EmployeeProfile> activeProfiles(UUID companyId) {
    return employees
        .findByCompanyIdAndStatusOrderByCodeAsc(companyId, EmployeeStatus.ACTIVE)
        .stream()
        .map(EmployeeFacadeImpl::toProfile)
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<BirthdayItem> activeBirthdays(UUID companyId) {
    return employees
        .findByCompanyIdAndStatusOrderByCodeAsc(companyId, EmployeeStatus.ACTIVE)
        .stream()
        .filter(e -> e.getDateOfBirth() != null)
        .map(e ->
            new BirthdayItem(
                e.getId(),
                e.getFullName(),
                e.getDateOfBirth().getMonthValue(),
                e.getDateOfBirth().getDayOfMonth()))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public List<ExpiringContractItem> contractsEndingBetween(
      UUID companyId, LocalDate from, LocalDate to) {
    List<EmploymentContract> ending = contracts.findEndingBetween(companyId, from, to);
    if (ending.isEmpty()) {
      return List.of();
    }
    Set<UUID> empIds =
        ending.stream().map(EmploymentContract::getEmployeeId).collect(Collectors.toSet());
    Map<UUID, Employee> byId =
        employees.findAllById(empIds).stream().collect(Collectors.toMap(Employee::getId, e -> e));
    List<ExpiringContractItem> out = new ArrayList<>(ending.size());
    for (EmploymentContract c : ending) {
      Employee e = byId.get(c.getEmployeeId());
      if (e != null) {
        out.add(
            new ExpiringContractItem(
                c.getId(),
                e.getId(),
                e.getCode(),
                e.getFullName(),
                e.getUnitId(),
                e.getAccountId(),
                c.getNumber(),
                c.getEndDate()));
      }
    }
    return List.copyOf(out);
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
              ? e.getAttendanceCode().strip().toLowerCase(Locale.ROOT)
              : e.getCode().strip().toLowerCase(Locale.ROOT);
      map.putIfAbsent(key, e.getId());
    }
    return map;
  }

  @Override
  @Transactional(readOnly = true)
  public List<CompanyHeadcountStats> headcountStats(
      Collection<UUID> companyIds, LocalDate start, LocalDate end, LocalDate asOf) {
    return reporting.headcountStats(companyIds, start, end, asOf);
  }

  @Override
  @Transactional(readOnly = true)
  public EmployeeDashboardStats hrDashboardStats(EmployeeDashboardStats.DashboardQuery query) {
    return reporting.hrDashboardStats(query);
  }

  @Override
  @Transactional(readOnly = true)
  public List<UnitHeadcountStats> unitHeadcountStats(
      UUID companyId, LocalDate start, LocalDate end, LocalDate asOf) {
    return reporting.unitHeadcountStats(companyId, start, end, asOf);
  }

  @Override
  @Transactional(readOnly = true)
  public Map<UUID, EmployeeLabel> employeeLabels(Collection<UUID> employeeIds) {
    if (employeeIds == null || employeeIds.isEmpty()) {
      return Map.of();
    }
    return employees.findAllById(Set.copyOf(employeeIds)).stream()
        .collect(
            Collectors.toUnmodifiableMap(
                Employee::getId,
                e -> new EmployeeLabel(e.getId(), e.getCode(), e.getFullName()),
                (a, b) -> a));
  }

  @Override
  @Transactional(readOnly = true)
  public Set<UUID> employeeRelatedTargets(UUID employeeId) {
    if (employeeId == null) {
      return Set.of();
    }
    Set<UUID> targets = new LinkedHashSet<>();
    targets.add(employeeId);
    contracts.findByEmployeeIdOrderByStartDateAsc(employeeId).stream()
        .map(EmploymentContract::getId)
        .forEach(targets::add);
    assignments.findByEmployeeIdOrderByStartDateAscKindAsc(employeeId).stream()
        .map(Assignment::getId)
        .forEach(targets::add);
    return Set.copyOf(targets);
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
