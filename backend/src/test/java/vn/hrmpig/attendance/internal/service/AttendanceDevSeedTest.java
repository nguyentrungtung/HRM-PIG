package vn.hrmpig.attendance.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.test.util.ReflectionTestUtils;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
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

/** Unit tests for {@link AttendanceDevSeed} (TASK-082 AC3). */
class AttendanceDevSeedTest {

  private final ShiftRepository shifts = mock(ShiftRepository.class);
  private final HolidayRepository holidays = mock(HolidayRepository.class);
  private final ShiftAssignmentRepository assignments = mock(ShiftAssignmentRepository.class);
  private final AttendanceLocationRepository locations = mock(AttendanceLocationRepository.class);
  private final AttendanceImportMappingRepository importMappings =
      mock(AttendanceImportMappingRepository.class);
  private final AttendancePunchRepository punches = mock(AttendancePunchRepository.class);
  private final TimesheetService timesheetService = mock(TimesheetService.class);
  private final EmployeeFacade employees = mock(EmployeeFacade.class);
  private final OrganizationFacade organization = mock(OrganizationFacade.class);

  @Test
  void coversPreviousYearAssignmentAndDraftTimesheetInJanuary() {
    UUID groupId = UUID.randomUUID();
    UUID companyId = UUID.randomUUID();
    UUID unitId = UUID.randomUUID();
    when(organization.groupId()).thenReturn(groupId);
    when(shifts.save(any(Shift.class)))
        .thenAnswer(inv -> {
          Shift shift = inv.getArgument(0);
          ReflectionTestUtils.setField(shift, "id", UUID.randomUUID());
          return shift;
        });
    when(employees.activeEmployees(companyId))
        .thenReturn(
            List.of(
                new EmployeeSummary(
                    UUID.randomUUID(),
                    companyId,
                    unitId,
                    "PIG00001",
                    "Nhân viên mẫu",
                    LocalDate.of(2020, 1, 1),
                    UUID.randomUUID(),
                    true,
                    null)));

    DevSeedContext context = new DevSeedContext();
    context.putCompany("PIG", companyId);
    context.putUnit("PIG", "HN-KD", unitId);
    context.putManagedUnit("PIG", "HN-KD");

    // 2026-01-15 09:00 Asia/Ho_Chi_Minh => 2-month punch window starts in 2025-11-15
    Clock januaryClock = Clock.fixed(Instant.parse("2026-01-15T02:00:00Z"), ZoneOffset.UTC);
    AttendanceDevSeed seeder =
        new AttendanceDevSeed(
            shifts,
            holidays,
            assignments,
            locations,
            importMappings,
            punches,
            timesheetService,
            employees,
            organization,
            januaryClock);
    seeder.seed(context);

    verify(shifts, times(2)).save(any(Shift.class));
    verify(holidays, times(2)).save(any());

    ArgumentCaptor<ShiftAssignment> assignmentCaptor =
        ArgumentCaptor.forClass(ShiftAssignment.class);
    verify(assignments).save(assignmentCaptor.capture());
    assertThat(assignmentCaptor.getValue().getFromDate()).isEqualTo(LocalDate.of(2025, 1, 1));

    InOrder order = inOrder(punches, timesheetService);
    order.verify(punches).saveAllAndFlush(any());
    order.verify(timesheetService).recompute(companyId, YearMonth.of(2025, 12));
  }
}
