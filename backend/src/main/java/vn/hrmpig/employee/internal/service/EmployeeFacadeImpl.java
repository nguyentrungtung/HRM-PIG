package vn.hrmpig.employee.internal.service;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import vn.hrmpig.employee.BirthdayItem;
import vn.hrmpig.employee.CompanyHeadcountStats;
import vn.hrmpig.employee.EmployeeDashboardStats;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.employee.ExpiringContractItem;
import vn.hrmpig.employee.UnitHeadcountStats;

/** Thin delegating facade of the employee module (ADR-0010 Rule 3). */
@Service
class EmployeeFacadeImpl implements EmployeeFacade {

  private final EmployeeLookupService lookups;
  private final EmployeeReportingQueryService reporting;

  EmployeeFacadeImpl(EmployeeLookupService lookups, EmployeeReportingQueryService reporting) {
    this.lookups = lookups;
    this.reporting = reporting;
  }

  @Override
  public Optional<EmployeeProfile> profile(UUID employeeId) {
    return lookups.profile(employeeId);
  }

  @Override
  public Optional<EmployeeProfile> profileByAccount(UUID accountId) {
    return lookups.profileByAccount(accountId);
  }

  @Override
  public Optional<EmployeeSummary> summary(UUID employeeId) {
    return lookups.summary(employeeId);
  }

  @Override
  public List<EmployeeSummary> activeEmployees(UUID companyId) {
    return lookups.activeEmployees(companyId);
  }

  @Override
  public List<EmployeeProfile> activeProfiles(UUID companyId) {
    return lookups.activeProfiles(companyId);
  }

  @Override
  public List<BirthdayItem> activeBirthdays(UUID companyId) {
    return lookups.activeBirthdays(companyId);
  }

  @Override
  public List<ExpiringContractItem> contractsEndingBetween(
      UUID companyId, LocalDate from, LocalDate to) {
    return lookups.contractsEndingBetween(companyId, from, to);
  }

  @Override
  public List<EmploymentSpan> employedBetween(UUID companyId, LocalDate from, LocalDate to) {
    return lookups.employedBetween(companyId, from, to);
  }

  @Override
  public void linkAttendanceCode(UUID companyId, UUID employeeId, String attendanceCode) {
    lookups.linkAttendanceCode(companyId, employeeId, attendanceCode);
  }

  @Override
  public Map<String, UUID> attendanceCodeMap(UUID companyId) {
    return lookups.attendanceCodeMap(companyId);
  }

  @Override
  public List<CompanyHeadcountStats> headcountStats(
      Collection<UUID> companyIds, LocalDate start, LocalDate end, LocalDate asOf) {
    return reporting.headcountStats(companyIds, start, end, asOf);
  }

  @Override
  public EmployeeDashboardStats hrDashboardStats(EmployeeDashboardStats.DashboardQuery query) {
    return reporting.hrDashboardStats(query);
  }

  @Override
  public List<UnitHeadcountStats> unitHeadcountStats(
      UUID companyId, LocalDate start, LocalDate end, LocalDate asOf) {
    return reporting.unitHeadcountStats(companyId, start, end, asOf);
  }

  @Override
  public Map<UUID, EmployeeLabel> employeeLabels(Collection<UUID> employeeIds) {
    return lookups.employeeLabels(employeeIds);
  }

  @Override
  public Set<UUID> employeeRelatedTargets(UUID employeeId) {
    return lookups.employeeRelatedTargets(employeeId);
  }
}
