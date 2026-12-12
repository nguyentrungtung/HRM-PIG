package vn.hrmpig.attendance.internal.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.internal.entity.AssignmentSettings;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping.ImportMappingSpec;
import vn.hrmpig.attendance.internal.entity.AttendanceLocation;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
import vn.hrmpig.attendance.internal.entity.ShiftSettings;
import vn.hrmpig.attendance.internal.repository.AttendanceImportMappingRepository;
import vn.hrmpig.attendance.internal.repository.AttendanceLocationRepository;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.repository.ShiftAssignmentRepository;
import vn.hrmpig.attendance.internal.repository.ShiftRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedOnly;
import vn.hrmpig.shared.devseed.DevSeedStep;

/**
 * Demo shifts, holidays and unit shift assignment (TASK-032): seeds "Hành chính" (08:00–17:00),
 * "Đêm" (22:00–06:00), two public holidays, and assigns "Hành chính" to each company's managed
 * unit.
 */
@Component
@DevSeedOnly
class AttendanceDevSeed implements DevSeedStep {

  private final ShiftRepository shifts;
  private final HolidayRepository holidays;
  private final ShiftAssignmentRepository assignments;
  private final AttendanceLocationRepository locations;
  private final AttendanceImportMappingRepository importMappings;
  private final OrganizationFacade organization;

  AttendanceDevSeed(
      ShiftRepository shifts,
      HolidayRepository holidays,
      ShiftAssignmentRepository assignments,
      AttendanceLocationRepository locations,
      AttendanceImportMappingRepository importMappings,
      OrganizationFacade organization) {
    this.shifts = shifts;
    this.holidays = holidays;
    this.assignments = assignments;
    this.locations = locations;
    this.importMappings = importMappings;
    this.organization = organization;
  }

  @Override
  public int order() {
    return 45;
  }

  @Override
  public void seed(DevSeedContext context) {
    UUID groupId = organization.groupId();
    int year = LocalDate.now().getYear();
    for (String company : context.companyCodes()) {
      UUID companyId = context.company(company);
      final Shift dayShift =
          shifts.save(
              new Shift(
                  groupId,
                  companyId,
                  new ShiftSettings(
                      "Hành chính", LocalTime.of(8, 0), LocalTime.of(17, 0), 60, 15, 15)));
      shifts.save(
          new Shift(
              groupId,
              companyId,
              new ShiftSettings("Đêm", LocalTime.of(22, 0), LocalTime.of(6, 0), 30, 10, 10)));
      holidays.save(new Holiday(groupId, companyId, LocalDate.of(year, 1, 1), "Tết Dương lịch"));
      holidays.save(new Holiday(groupId, companyId, LocalDate.of(year, 4, 30), "Ngày Chiến thắng"));
      assignments.save(
          new ShiftAssignment(
              groupId,
              companyId,
              new AssignmentSettings(
                  dayShift.getId(),
                  AssignmentTargetType.UNIT,
                  context.managedUnit(company),
                  null,
                  LocalDate.of(year, 1, 1),
                  null)));
      AttendanceLocation loc =
          new AttendanceLocation(groupId, companyId, context.managedUnit(company));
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
  }
}
