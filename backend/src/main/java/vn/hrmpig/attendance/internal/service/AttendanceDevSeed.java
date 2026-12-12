package vn.hrmpig.attendance.internal.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.attendance.internal.entity.AssignmentSettings;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
import vn.hrmpig.attendance.internal.entity.ShiftSettings;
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
  private final OrganizationFacade organization;

  AttendanceDevSeed(
      ShiftRepository shifts,
      HolidayRepository holidays,
      ShiftAssignmentRepository assignments,
      OrganizationFacade organization) {
    this.shifts = shifts;
    this.holidays = holidays;
    this.assignments = assignments;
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
    }
  }
}
