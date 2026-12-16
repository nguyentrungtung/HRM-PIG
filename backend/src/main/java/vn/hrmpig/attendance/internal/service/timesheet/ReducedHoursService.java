package vn.hrmpig.attendance.internal.service.timesheet;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.ReducedHoursRequest;
import vn.hrmpig.attendance.internal.dto.ReducedHoursResponse;
import vn.hrmpig.attendance.internal.entity.ReducedHours;
import vn.hrmpig.attendance.internal.repository.ReducedHoursRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmploymentSpan;
import vn.hrmpig.employee.Gender;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Legal reduced working hours of female employees (TASK-036 Q16, AC29): nursing a child under 12
 * months, or menstruation at most 3 days a month.
 */
@Service
public class ReducedHoursService {

  private static final int MENSTRUATION_DAYS_A_MONTH = 3;
  private static final LocalDate EVER = LocalDate.of(1900, 1, 1);
  private static final LocalDate NEVER = LocalDate.of(9999, 12, 31);

  private final ReducedHoursRepository entries;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;

  ReducedHoursService(
      ReducedHoursRepository entries,
      EmployeeFacade employees,
      OrganizationFacade organization,
      AttendanceGuard guard) {
    this.entries = entries;
    this.employees = employees;
    this.organization = organization;
    this.guard = guard;
  }

  /** Entries of {@code companyId} inside the caller's scope, newest first. */
  @Transactional(readOnly = true)
  public List<ReducedHoursResponse> list(UUID companyId, UUID employeeId) {
    guard.checkTimesheetView(companyId);
    Map<UUID, EmploymentSpan> staff = reachable(companyId, guard.caller());
    return entries.findByCompanyIdOrderByFromDateDesc(companyId).stream()
        .filter(r -> employeeId == null || employeeId.equals(r.getEmployeeId()))
        .filter(r -> staff.containsKey(r.getEmployeeId()))
        .map(r -> toResponse(r, staff.get(r.getEmployeeId())))
        .toList();
  }

  /** Records reduced hours of a woman of the company. */
  @Transactional
  public ReducedHoursResponse create(UUID companyId, ReducedHoursRequest request) {
    guard.checkTimesheetUpdate(companyId);
    EmploymentSpan employee = reachable(companyId, guard.caller()).get(request.employeeId());
    if (employee == null) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not found");
    }
    check(companyId, employee, request);
    ReducedHours entry =
        new ReducedHours(organization.groupId(), companyId, employee.id(), request.kind());
    entry.apply(request.fromDate(), request.toDate(), request.minutes(), blankToNull(request));
    return toResponse(entries.saveAndFlush(entry), employee);
  }

  /** Deletes an entry. */
  @Transactional
  public void delete(UUID id) {
    ReducedHours entry =
        entries
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Not found"));
    guard.checkTimesheetUpdate(entry.getCompanyId());
    if (!reachable(entry.getCompanyId(), guard.caller()).containsKey(entry.getEmployeeId())) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Not found");
    }
    entries.delete(entry);
  }

  private void check(UUID companyId, EmploymentSpan employee, ReducedHoursRequest request) {
    require(!request.toDate().isBefore(request.fromDate()), "the range ends before it starts");
    require(employee.gender() == Gender.FEMALE, "reduced hours are for female employees");
    List<ReducedHours> sameKind =
        entries.findOverlapping(companyId, EVER, NEVER).stream()
            .filter(r -> r.getEmployeeId().equals(employee.id()) && r.getKind() == request.kind())
            .toList();
    require(
        sameKind.stream()
            .noneMatch(r ->
                !r.getFromDate().isAfter(request.toDate())
                    && !r.getToDate().isBefore(request.fromDate())),
        "it overlaps another entry of the same kind");
    if (request.kind() == ReducedHours.Kind.MENSTRUATION) {
      for (YearMonth month = YearMonth.from(request.fromDate());
          !month.isAfter(YearMonth.from(request.toDate()));
          month = month.plusMonths(1)) {
        long days = daysIn(month, request.fromDate(), request.toDate());
        for (ReducedHours r : sameKind) {
          days += daysIn(month, r.getFromDate(), r.getToDate());
        }
        require(days <= MENSTRUATION_DAYS_A_MONTH, "menstruation is at most 3 days a month");
      }
    }
  }

  private static long daysIn(YearMonth month, LocalDate from, LocalDate to) {
    LocalDate start = from.isAfter(month.atDay(1)) ? from : month.atDay(1);
    LocalDate end = to.isBefore(month.atEndOfMonth()) ? to : month.atEndOfMonth();
    return end.isBefore(start) ? 0 : ChronoUnit.DAYS.between(start, end) + 1;
  }

  private Map<UUID, EmploymentSpan> reachable(UUID companyId, CallerAccess caller) {
    return employees.employedBetween(companyId, EVER, NEVER).stream()
        .filter(e -> caller.reaches(companyId, e.unitId(), e.accountId()))
        .collect(Collectors.toMap(EmploymentSpan::id, e -> e));
  }

  private static String blankToNull(ReducedHoursRequest request) {
    return request.note() == null || request.note().isBlank() ? null : request.note().strip();
  }

  private static void require(boolean condition, String detail) {
    if (!condition) {
      throw new BusinessException(AttendanceErrorCode.REDUCED_HOURS_INVALID, detail);
    }
  }

  private static ReducedHoursResponse toResponse(ReducedHours r, EmploymentSpan employee) {
    return new ReducedHoursResponse(
        r.getId(),
        r.getEmployeeId(),
        employee.code(),
        employee.fullName(),
        r.getKind(),
        r.getFromDate(),
        r.getToDate(),
        r.getMinutes(),
        r.getNote());
  }
}
