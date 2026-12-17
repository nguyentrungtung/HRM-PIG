package vn.hrmpig.attendance.internal.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.internal.entity.AssignmentSettings;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping.ImportMappingSpec;
import vn.hrmpig.attendance.internal.entity.AttendanceLocation;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
import vn.hrmpig.attendance.internal.entity.ShiftSettings;
import vn.hrmpig.attendance.internal.repository.AttendanceImportMappingRepository;
import vn.hrmpig.attendance.internal.repository.AttendanceLocationRepository;
import vn.hrmpig.attendance.internal.repository.AttendancePunchRepository;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.repository.ShiftAssignmentRepository;
import vn.hrmpig.attendance.internal.repository.ShiftRepository;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetService;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo shifts, holidays, unit shift assignment, 2-month attendance punches and previous-month draft
 * timesheet (TASK-032, TASK-036, TASK-062, TASK-082): seeds "Hành chính" (08:00–17:00), "Đêm"
 * (22:00–06:00), public holidays, assigns "Hành chính" to each company's managed unit covering the
 * full 2-month punch window, generates punches for its active staff with normal, late, early-leave
 * and missing-checkout days, and computes the previous month's draft timesheet.
 */
@Component
@DevSeedOnly
class AttendanceDevSeed implements DevSeedStep {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final ShiftRepository shifts;
  private final HolidayRepository holidays;
  private final ShiftAssignmentRepository assignments;
  private final AttendanceLocationRepository locations;
  private final AttendanceImportMappingRepository importMappings;
  private final AttendancePunchRepository punches;
  private final TimesheetService timesheetService;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final Clock clock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AttendanceDevSeed(
      ShiftRepository shifts,
      HolidayRepository holidays,
      ShiftAssignmentRepository assignments,
      AttendanceLocationRepository locations,
      AttendanceImportMappingRepository importMappings,
      AttendancePunchRepository punches,
      TimesheetService timesheetService,
      EmployeeFacade employees,
      OrganizationFacade organization,
      Clock clock) {
    this.shifts = shifts;
    this.holidays = holidays;
    this.assignments = assignments;
    this.locations = locations;
    this.importMappings = importMappings;
    this.punches = punches;
    this.timesheetService = timesheetService;
    this.employees = employees;
    this.organization = organization;
    this.clock = clock;
  }

  @Override
  public int order() {
    return 45;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    YearMonth prevMonth = YearMonth.from(today).minusMonths(1);
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      UUID unitId = context.managedUnit(company);
      seedCompanySetup(groupId, companyId, unitId, today);
      seedTwoMonthsPunches(groupId, companyId, unitId, today);
      timesheetService.recompute(companyId, prevMonth);
    }
  }

  private void seedCompanySetup(UUID groupId, UUID companyId, UUID unitId, LocalDate today) {
    int year = today.getYear();
    final Shift dayShift =
        shifts.save(
            new Shift(
                groupId,
                companyId,
                new ShiftSettings(
                    "Hành chính",
                    LocalTime.of(8, 0),
                    LocalTime.of(17, 0),
                    60,
                    15,
                    15,
                    officeWeek())));
    shifts.save(
        new Shift(
            groupId,
            companyId,
            new ShiftSettings(
                "Đêm", LocalTime.of(22, 0), LocalTime.of(6, 0), 30, 10, 10, List.of())));
    holidays.save(new Holiday(groupId, companyId, LocalDate.of(year, 1, 1), "Tết Dương lịch"));
    holidays.save(new Holiday(groupId, companyId, LocalDate.of(year, 4, 30), "Ngày Chiến thắng"));
    LocalDate assignmentFrom = LocalDate.of(today.minusMonths(2).getYear(), 1, 1);
    assignments.save(
        new ShiftAssignment(
            groupId,
            companyId,
            new AssignmentSettings(
                dayShift.getId(), AssignmentTargetType.UNIT, unitId, null, assignmentFrom, null)));
    AttendanceLocation loc = new AttendanceLocation(groupId, companyId, unitId);
    loc.update(
        List.of("127.0.0.1/32", "10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"),
        21.028511,
        105.804817,
        200);
    locations.save(loc);
    importMappings.save(
        new AttendanceImportMapping(
            groupId,
            companyId,
            new ImportMappingSpec(
                "Máy chấm công chuẩn (ZKTeco)",
                "Mã CC",
                "SINGLE",
                "Thời gian",
                "yyyy-MM-dd HH:mm:ss",
                null,
                null,
                null,
                null,
                1)));
  }

  private void seedTwoMonthsPunches(UUID groupId, UUID companyId, UUID unitId, LocalDate today) {
    Set<LocalDate> holidayDates =
        Set.of(LocalDate.of(today.getYear(), 1, 1), LocalDate.of(today.getYear(), 4, 30));
    List<EmployeeSummary> unitStaff =
        employees.activeEmployees(companyId).stream()
            .filter(emp -> unitId.equals(emp.unitId()))
            .toList();
    List<AttendancePunch> batch = new ArrayList<>();
    LocalDate start = today.minusMonths(2);
    for (EmployeeSummary emp : unitStaff) {
      int workDayIndex = 0;
      for (LocalDate day = start; day.isBefore(today); day = day.plusDays(1)) {
        if (isOffDay(day, holidayDates)) {
          continue;
        }
        workDayIndex++;
        addDayPunches(batch, groupId, companyId, emp, day, workDayIndex);
      }
    }
    punches.saveAllAndFlush(batch);
  }

  private static boolean isOffDay(LocalDate day, Set<LocalDate> holidayDates) {
    DayOfWeek dow = day.getDayOfWeek();
    return dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY || holidayDates.contains(day);
  }

  private static void addDayPunches(
      List<AttendancePunch> batch,
      UUID groupId,
      UUID companyId,
      EmployeeSummary emp,
      LocalDate day,
      int workDayIndex) {
    LocalTime checkIn = workDayIndex % 7 == 1 ? LocalTime.of(8, 30) : LocalTime.of(7, 55);
    batch.add(
        AttendancePunch.seed(
            groupId, companyId, emp.id(), toInstant(day, checkIn), day, emp.accountId()));
    if (workDayIndex % 11 == 3) {
      return; // thiếu check-out
    }
    LocalTime checkOut = workDayIndex % 9 == 2 ? LocalTime.of(16, 15) : LocalTime.of(17, 5);
    batch.add(
        AttendancePunch.seed(
            groupId, companyId, emp.id(), toInstant(day, checkOut), day, emp.accountId()));
  }

  private static Instant toInstant(LocalDate day, LocalTime time) {
    return day.atTime(time).atZone(VN_ZONE).toInstant();
  }

  /** Mon–Fri 08:00–12:00 + 13:00–17:00, Saturday morning only (TASK-036 AC23). */
  private static List<ShiftSession> officeWeek() {
    List<ShiftSession> week = new ArrayList<>();
    for (int dow = 1; dow <= 5; dow++) {
      week.add(
          new ShiftSession(
              dow, ShiftSession.Kind.MORNING, LocalTime.of(8, 0), LocalTime.of(12, 0)));
      week.add(
          new ShiftSession(
              dow, ShiftSession.Kind.AFTERNOON, LocalTime.of(13, 0), LocalTime.of(17, 0)));
    }
    week.add(
        new ShiftSession(6, ShiftSession.Kind.MORNING, LocalTime.of(8, 0), LocalTime.of(12, 0)));
    return week;
  }
}
