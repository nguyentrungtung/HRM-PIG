package vn.hrmpig.attendance.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.ShiftSession;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.dto.ShiftRequest;
import vn.hrmpig.attendance.internal.dto.ShiftResponse;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftSettings;
import vn.hrmpig.attendance.internal.repository.ShiftAssignmentRepository;
import vn.hrmpig.attendance.internal.repository.ShiftRepository;
import vn.hrmpig.attendance.internal.service.schedule.ShiftSessionRules;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Manages work shifts of a company (CA_LAM, US-19, BR-14). */
@Service
public class ShiftService {

  private static final UUID NO_ID = new UUID(0L, 0L);

  private final ShiftRepository shifts;
  private final ShiftAssignmentRepository assignments;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;

  /** Wires repositories, organization facade and guard. */
  public ShiftService(
      ShiftRepository shifts,
      ShiftAssignmentRepository assignments,
      OrganizationFacade organization,
      AttendanceGuard guard) {
    this.shifts = shifts;
    this.assignments = assignments;
    this.organization = organization;
    this.guard = guard;
  }

  /** Lists all shifts of {@code companyId}. */
  @Transactional(readOnly = true)
  public List<ShiftResponse> list(UUID companyId) {
    guard.checkView(companyId);
    checkCompanyVisible(companyId);
    return shifts.findByCompanyIdOrderByStartTimeAscNameAsc(companyId).stream()
        .map(ShiftService::toResponse)
        .toList();
  }

  /** Creates a shift in {@code companyId}. */
  @Transactional
  public ShiftResponse create(UUID companyId, ShiftRequest request) {
    guard.checkManage(companyId);
    checkCompanyVisible(companyId);
    ShiftSettings settings = validate(companyId, request, NO_ID);
    Shift created = shifts.saveAndFlush(new Shift(organization.groupId(), companyId, settings));
    return toResponse(created);
  }

  /** Updates an existing shift. */
  @Transactional
  public ShiftResponse update(UUID id, ShiftRequest request) {
    Shift shift = load(id);
    guard.checkManage(shift.getCompanyId());
    StaleEdits.check(request.version(), shift.getVersion());
    ShiftSettings settings = validate(shift.getCompanyId(), request, shift.getId());
    shift.apply(settings);
    return toResponse(shifts.saveAndFlush(shift));
  }

  /** Deletes a shift unless it is referenced by a shift assignment. */
  @Transactional
  public void delete(UUID id) {
    Shift shift = load(id);
    guard.checkDelete(shift.getCompanyId());
    if (assignments.existsByShiftId(id)) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_IN_USE);
    }
    shifts.delete(shift);
    shifts.flush();
  }

  private Shift load(UUID id) {
    return shifts
        .findById(id)
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Shift not found"));
  }

  private void checkCompanyVisible(UUID companyId) {
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }

  private ShiftSettings validate(UUID companyId, ShiftRequest request, UUID exceptId) {
    if (request.startTime().equals(request.endTime())) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_ZERO_DURATION);
    }
    String name = request.name().strip();
    ShiftSpec probe =
        new ShiftSpec(
            exceptId,
            name,
            request.startTime(),
            request.endTime(),
            request.breakMinutes(),
            request.lateGraceMinutes(),
            request.earlyLeaveGraceMinutes());
    if (request.breakMinutes() >= probe.durationMinutes()) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_BREAK_TOO_LONG);
    }
    List<ShiftSession> sessions = request.sessions() == null ? List.of() : request.sessions();
    ShiftSessionRules.validate(sessions);
    if (shifts.existsByCompanyIdAndNameIgnoreCaseAndIdNot(companyId, name, exceptId)) {
      throw new BusinessException(AttendanceErrorCode.DUPLICATE_SHIFT_NAME);
    }
    return new ShiftSettings(
        name,
        request.startTime(),
        request.endTime(),
        request.breakMinutes(),
        request.lateGraceMinutes(),
        request.earlyLeaveGraceMinutes(),
        sessions);
  }

  static ShiftResponse toResponse(Shift shift) {
    ShiftSpec spec = shift.toSpec();
    return new ShiftResponse(
        shift.getId(),
        shift.getCompanyId(),
        shift.getName(),
        shift.getStartTime(),
        shift.getEndTime(),
        shift.getBreakMinutes(),
        shift.getLateGraceMinutes(),
        shift.getEarlyLeaveGraceMinutes(),
        spec.overnight(),
        spec.sessions(),
        shift.getVersion());
  }
}
