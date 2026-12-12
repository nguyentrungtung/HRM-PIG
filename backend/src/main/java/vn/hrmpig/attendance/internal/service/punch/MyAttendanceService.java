package vn.hrmpig.attendance.internal.service.punch;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.dto.MyAttendanceCalendarResponse;
import vn.hrmpig.attendance.internal.dto.MyAttendanceDayDto;
import vn.hrmpig.attendance.internal.dto.PunchResponse;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;
import vn.hrmpig.attendance.internal.entity.Holiday;
import vn.hrmpig.attendance.internal.repository.AttendancePunchRepository;
import vn.hrmpig.attendance.internal.repository.HolidayRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Computes the signed-in employee's monthly attendance calendar (US-20 AC3, BR-16). */
@Service
public class MyAttendanceService {

  private final AttendanceGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final AttendanceFacade attendance;
  private final HolidayRepository holidays;
  private final AttendancePunchRepository punches;

  MyAttendanceService(
      AttendanceGuard guard,
      EmployeeFacade employees,
      OrganizationFacade organization,
      AttendanceFacade attendance,
      HolidayRepository holidays,
      AttendancePunchRepository punches) {
    this.guard = guard;
    this.employees = employees;
    this.organization = organization;
    this.attendance = attendance;
    this.holidays = holidays;
    this.punches = punches;
  }

  /** Returns daily punches, shift, workday, and late/early minutes for {@code month}. */
  @Transactional(readOnly = true)
  public MyAttendanceCalendarResponse myCalendar(YearMonth month) {
    EmployeeProfile profile =
        employees
            .profileByAccount(guard.caller().accountId())
            .orElseThrow(
                () ->
                    new BusinessException(
                        AttendanceErrorCode.EMPLOYEE_NOT_LINKED,
                        "Account is not linked to an employee record"));

    LocalDate firstDay = month.atDay(1);
    LocalDate lastDay = month.atEndOfMonth();
    Set<Integer> weeklyOff =
        Set.copyOf(organization.weeklyDaysOff(profile.companyId()).orElse(List.of()));
    Set<LocalDate> holidayDates = loadHolidays(profile.companyId(), firstDay, lastDay);
    Map<LocalDate, List<AttendancePunch>> byDate =
        groupPunches(profile.companyId(), profile.id(), firstDay, lastDay);

    int totalWorkdays = 0;
    int totalLate = 0;
    int totalEarly = 0;
    List<MyAttendanceDayDto> days = new ArrayList<>(month.lengthOfMonth());
    for (LocalDate date = firstDay; !date.isAfter(lastDay); date = date.plusDays(1)) {
      MyAttendanceDayDto day =
          buildDay(
              profile,
              date,
              weeklyOff.contains(date.getDayOfWeek().getValue()),
              holidayDates.contains(date),
              byDate.getOrDefault(date, List.of()));
      totalWorkdays += day.workday();
      totalLate += day.lateMinutes();
      totalEarly += day.earlyLeaveMinutes();
      days.add(day);
    }

    int standardWorkdays = attendance.standardWorkdays(profile.companyId(), month);
    return new MyAttendanceCalendarResponse(
        month.toString(),
        profile.id(),
        profile.fullName(),
        standardWorkdays,
        totalWorkdays,
        totalLate,
        totalEarly,
        days);
  }

  private Set<LocalDate> loadHolidays(UUID companyId, LocalDate from, LocalDate to) {
    return holidays
        .findByCompanyIdAndHolidayDateBetweenOrderByHolidayDateAsc(companyId, from, to)
        .stream()
        .map(Holiday::getHolidayDate)
        .collect(Collectors.toSet());
  }

  private Map<LocalDate, List<AttendancePunch>> groupPunches(
      UUID companyId, UUID employeeId, LocalDate from, LocalDate to) {
    Map<LocalDate, List<AttendancePunch>> byDate = new LinkedHashMap<>();
    for (AttendancePunch punch :
        punches.findByCompanyIdAndEmployeeIdAndWorkDateBetweenOrderByPunchedAtAsc(
            companyId, employeeId, from, to)) {
      byDate.computeIfAbsent(punch.getWorkDate(), ignored -> new ArrayList<>()).add(punch);
    }
    return byDate;
  }

  private MyAttendanceDayDto buildDay(
      EmployeeProfile profile,
      LocalDate date,
      boolean weekend,
      boolean holiday,
      List<AttendancePunch> dayPunches) {
    Optional<ShiftSpec> shiftOpt =
        attendance.resolveShift(profile.companyId(), profile.id(), date);
    int workday = dayPunches.size() >= 2 ? 1 : 0;
    int lateMinutes = 0;
    int earlyMinutes = 0;

    if (shiftOpt.isPresent() && !dayPunches.isEmpty() && !weekend && !holiday) {
      ShiftSpec shift = shiftOpt.get();
      lateMinutes = computeLateMinutes(date, shift, dayPunches.getFirst());
      if (dayPunches.size() >= 2) {
        earlyMinutes = computeEarlyMinutes(date, shift, dayPunches.getLast());
      }
    }

    List<PunchResponse> punchDtos = dayPunches.stream().map(WebPunchService::toResponse).toList();
    return new MyAttendanceDayDto(
        date,
        shiftOpt.map(ShiftSpec::name).orElse(null),
        shiftOpt.map(ShiftSpec::startTime).orElse(null),
        shiftOpt.map(ShiftSpec::endTime).orElse(null),
        weekend,
        holiday,
        workday,
        lateMinutes,
        earlyMinutes,
        punchDtos);
  }

  private static int computeLateMinutes(LocalDate date, ShiftSpec shift, AttendancePunch first) {
    LocalDateTime graceStart =
        LocalDateTime.of(date, shift.startTime()).plusMinutes(shift.lateGraceMinutes());
    LocalDateTime firstTime =
        LocalDateTime.ofInstant(first.getPunchedAt(), WebPunchService.DEFAULT_ZONE);
    return firstTime.isAfter(graceStart)
        ? (int) Duration.between(graceStart, firstTime).toMinutes()
        : 0;
  }

  private static int computeEarlyMinutes(LocalDate date, ShiftSpec shift, AttendancePunch last) {
    LocalDateTime shiftEnd =
        shift.overnight()
            ? LocalDateTime.of(date.plusDays(1), shift.endTime())
            : LocalDateTime.of(date, shift.endTime());
    LocalDateTime graceEnd = shiftEnd.minusMinutes(shift.earlyLeaveGraceMinutes());
    LocalDateTime lastTime =
        LocalDateTime.ofInstant(last.getPunchedAt(), WebPunchService.DEFAULT_ZONE);
    return lastTime.isBefore(graceEnd)
        ? (int) Duration.between(lastTime, graceEnd).toMinutes()
        : 0;
  }
}
