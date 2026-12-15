package vn.hrmpig.attendance.internal.service.punch;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.internal.dto.PunchResponse;
import vn.hrmpig.attendance.internal.dto.WebPunchRequest;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;
import vn.hrmpig.attendance.internal.repository.AttendancePunchRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetPeriodLock;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Handles self-service web attendance punches (US-20 AC1, AC2, BR-18). */
@Service
public class WebPunchService {

  static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final AttendanceGuard guard;
  private final EmployeeFacade employees;
  private final OrganizationFacade organization;
  private final AttendanceFacade attendance;
  private final AttendanceLocationService locations;
  private final AttendancePunchRepository punches;
  private final TimesheetPeriodLock periodLock;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  WebPunchService(
      AttendanceGuard guard,
      EmployeeFacade employees,
      OrganizationFacade organization,
      AttendanceFacade attendance,
      AttendanceLocationService locations,
      AttendancePunchRepository punches,
      TimesheetPeriodLock periodLock) {
    this.guard = guard;
    this.employees = employees;
    this.organization = organization;
    this.attendance = attendance;
    this.locations = locations;
    this.punches = punches;
    this.periodLock = periodLock;
  }

  /** Records a web punch using server time after verifying IP CIDR or GPS radius. */
  @Transactional
  public PunchResponse punch(WebPunchRequest request, String clientIp) {
    UUID accountId = guard.caller().accountId();
    EmployeeProfile profile =
        employees
            .profileByAccount(accountId)
            .orElseThrow(() ->
                new BusinessException(
                    AttendanceErrorCode.EMPLOYEE_NOT_LINKED,
                    "Account is not linked to an employee record"));

    LocationSpec spec =
        locations
            .resolveEffective(profile.unitId())
            .orElseThrow(() ->
                new BusinessException(
                    AttendanceErrorCode.OUTSIDE_ALLOWED_AREA,
                    "No attendance location configured for your branch"));

    Double lat = request == null ? null : request.latitude();
    Double lon = request == null ? null : request.longitude();
    if (!LocationMatcher.matches(spec, clientIp, lat, lon)) {
      throw new BusinessException(
          AttendanceErrorCode.OUTSIDE_ALLOWED_AREA,
          "You are outside the allowed IP network or GPS radius");
    }

    Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    LocalDateTime localNow = LocalDateTime.ofInstant(now, DEFAULT_ZONE);
    LocalDate workDate =
        attendance
            .resolvePunchWorkDate(profile.companyId(), profile.id(), localNow)
            .orElse(localNow.toLocalDate());
    if (periodLock.locked(profile.companyId(), workDate, workDate)) {
      throw new BusinessException(AttendanceErrorCode.TIMESHEET_CLOSED, "Bảng công tháng đã chốt");
    }

    AttendancePunch entity =
        AttendancePunch.web(organization.groupId(), profile, now, workDate, clientIp, request);
    try {
      AttendancePunch saved = punches.saveAndFlush(entity);
      return toResponse(saved);
    } catch (DataIntegrityViolationException ex) {
      return punches
          .findByCompanyIdAndEmployeeIdAndWorkDateBetweenOrderByPunchedAtAsc(
              profile.companyId(), profile.id(), workDate, workDate)
          .stream()
          .filter(p -> p.getPunchedAt().equals(now))
          .findFirst()
          .map(WebPunchService::toResponse)
          .orElseThrow(() -> ex);
    }
  }

  static PunchResponse toResponse(AttendancePunch p) {
    return new PunchResponse(
        p.getId(),
        p.getEmployeeId(),
        p.getPunchedAt(),
        p.getWorkDate(),
        p.getSource(),
        p.getClientIp(),
        p.getLatitude(),
        p.getLongitude());
  }
}
