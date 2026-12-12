package vn.hrmpig.attendance.internal.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.ShiftSpec;
import vn.hrmpig.attendance.internal.dto.ShiftAssignmentRequest;
import vn.hrmpig.attendance.internal.dto.ShiftAssignmentResponse;
import vn.hrmpig.attendance.internal.entity.AssignmentSettings;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;
import vn.hrmpig.attendance.internal.entity.Shift;
import vn.hrmpig.attendance.internal.entity.ShiftAssignment;
import vn.hrmpig.attendance.internal.repository.ShiftAssignmentRepository;
import vn.hrmpig.attendance.internal.repository.ShiftRepository;
import vn.hrmpig.attendance.internal.service.schedule.ShiftScheduleResolver;
import vn.hrmpig.attendance.internal.service.schedule.ShiftScheduleResolver.AssignmentRule;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.StaleEdits;

/**
 * Manages shift assignments for units and employees, enforces non-overlapping date ranges per
 * target (AC3), and resolves effective shifts and punch work-dates (AC1, AC2).
 */
@Service
public class ShiftAssignmentService {

  private static final LocalDate FAR_FUTURE = LocalDate.of(9999, 12, 31);
  private static final UUID NO_ID = new UUID(0L, 0L);

  private final ShiftAssignmentRepository assignments;
  private final ShiftRepository shifts;
  private final OrganizationFacade organization;
  private final EmployeeFacade employees;
  private final AttendanceGuard guard;

  /** Wires repositories, facades and guard. */
  public ShiftAssignmentService(
      ShiftAssignmentRepository assignments,
      ShiftRepository shifts,
      OrganizationFacade organization,
      EmployeeFacade employees,
      AttendanceGuard guard) {
    this.assignments = assignments;
    this.shifts = shifts;
    this.organization = organization;
    this.employees = employees;
    this.guard = guard;
  }

  /** Paginated shift assignments of {@code companyId}. */
  @Transactional(readOnly = true)
  public PageResponse<ShiftAssignmentResponse> list(UUID companyId, int page, int size) {
    guard.checkView(companyId);
    if (!organization.companyVisible(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
    int clampedSize = Math.clamp(size, 1, PageResponse.MAX_SIZE);
    int clampedPage = Math.max(0, page);
    Page<ShiftAssignment> found =
        assignments.findByCompanyIdOrderByFromDateDescCreatedAtDesc(
            companyId, PageRequest.of(clampedPage, clampedSize));
    List<ShiftAssignmentResponse> content = mapResponses(companyId, found.getContent());
    return new PageResponse<>(
        content,
        found.getNumber(),
        found.getSize(),
        found.getTotalElements(),
        found.getTotalPages());
  }

  /** Creates a shift assignment in {@code companyId}. */
  @Transactional
  public ShiftAssignmentResponse create(UUID companyId, ShiftAssignmentRequest request) {
    guard.checkManage(companyId);
    lockCompanyOrThrow(companyId);
    AssignmentSettings settings = validate(companyId, request, NO_ID);
    ShiftAssignment saved =
        assignments.saveAndFlush(new ShiftAssignment(organization.groupId(), companyId, settings));
    return mapResponses(companyId, List.of(saved)).getFirst();
  }

  /** Updates an existing shift assignment. */
  @Transactional
  public ShiftAssignmentResponse update(UUID id, ShiftAssignmentRequest request) {
    ShiftAssignment existing = load(id);
    UUID companyId = existing.getCompanyId();
    guard.checkManage(companyId);
    lockCompanyOrThrow(companyId);
    StaleEdits.check(request.version(), existing.getVersion());
    AssignmentSettings settings = validate(companyId, request, existing.getId());
    existing.apply(settings);
    ShiftAssignment saved = assignments.saveAndFlush(existing);
    return mapResponses(companyId, List.of(saved)).getFirst();
  }

  /** Deletes a shift assignment. */
  @Transactional
  public void delete(UUID id) {
    ShiftAssignment existing = load(id);
    guard.checkDelete(existing.getCompanyId());
    assignments.delete(existing);
    assignments.flush();
  }

  /** Resolves the effective shift of an employee on {@code date} (AC2). */
  @Transactional(readOnly = true)
  public Optional<ShiftSpec> resolveShift(UUID companyId, UUID employeeId, LocalDate date) {
    return employees
        .summary(employeeId)
        .filter(emp -> emp.companyId().equals(companyId))
        .flatMap(emp -> resolveForEmployee(companyId, emp, date));
  }

  /** Resolves the work-date of {@code punchTime} for {@code employeeId} (AC1). */
  @Transactional(readOnly = true)
  public Optional<LocalDate> resolvePunchWorkDate(
      UUID companyId, UUID employeeId, LocalDateTime punchTime) {
    LocalDate base = punchTime.toLocalDate();
    for (int offset = -1; offset <= 1; offset++) {
      LocalDate candidate = base.plusDays(offset);
      Optional<ShiftSpec> shift = resolveShift(companyId, employeeId, candidate);
      if (shift.isPresent()
          && ShiftScheduleResolver.matchesOccurrence(shift.get(), candidate, punchTime)) {
        return Optional.of(candidate);
      }
    }
    return Optional.empty();
  }

  private Optional<ShiftSpec> resolveForEmployee(
      UUID companyId, EmployeeSummary emp, LocalDate date) {
    List<UUID> ancestry =
        organization.unitAncestry(emp.unitId()).stream().map(UnitLink::unitId).toList();
    List<UUID> unitQuery = ancestry.isEmpty() ? List.of(NO_ID) : ancestry;
    List<ShiftAssignment> active =
        assignments.findActiveForEmployeeOrUnits(companyId, emp.id(), unitQuery, date, date);
    if (active.isEmpty()) {
      return Optional.empty();
    }
    Map<UUID, ShiftSpec> shiftMap =
        shifts
            .findAllById(
                active.stream().map(ShiftAssignment::getShiftId).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(Shift::getId, Shift::toSpec));
    List<AssignmentRule> rules =
        active.stream()
            .map(a -> toRule(a, shiftMap.get(a.getShiftId())))
            .filter(Objects::nonNull)
            .toList();
    return ShiftScheduleResolver.resolveShift(emp.id(), ancestry, date, rules);
  }

  private static AssignmentRule toRule(ShiftAssignment a, ShiftSpec spec) {
    if (spec == null) {
      return null;
    }
    return a.getTargetType() == AssignmentTargetType.EMPLOYEE
        ? AssignmentRule.forEmployee(a.getEmployeeId(), spec, a.getFromDate(), a.getToDate())
        : AssignmentRule.forUnit(a.getUnitId(), spec, a.getFromDate(), a.getToDate());
  }

  private AssignmentSettings validate(
      UUID companyId, ShiftAssignmentRequest request, UUID exceptId) {
    if (request.toDate() != null && request.toDate().isBefore(request.fromDate())) {
      throw new BusinessException(AttendanceErrorCode.INVALID_DATE_RANGE);
    }
    shifts
        .findById(request.shiftId())
        .filter(s -> s.getCompanyId().equals(companyId))
        .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "Shift not found"));
    LocalDate effectiveEnd = request.toDate() != null ? request.toDate() : FAR_FUTURE;
    if (request.targetType() == AssignmentTargetType.UNIT) {
      validateUnitTarget(companyId, request, effectiveEnd, exceptId);
      return new AssignmentSettings(
          request.shiftId(),
          AssignmentTargetType.UNIT,
          request.unitId(),
          null,
          request.fromDate(),
          request.toDate());
    }
    validateEmployeeTarget(companyId, request, effectiveEnd, exceptId);
    return new AssignmentSettings(
        request.shiftId(),
        AssignmentTargetType.EMPLOYEE,
        null,
        request.employeeId(),
        request.fromDate(),
        request.toDate());
  }

  private void validateUnitTarget(
      UUID companyId, ShiftAssignmentRequest request, LocalDate effectiveEnd, UUID exceptId) {
    if (request.unitId() == null || request.employeeId() != null) {
      throw new BusinessException(AttendanceErrorCode.INVALID_ASSIGNMENT_TARGET);
    }
    boolean belongs =
        organization.unitCompanyId(request.unitId()).filter(companyId::equals).isPresent();
    if (!belongs) {
      throw new BusinessException(AttendanceErrorCode.INVALID_ASSIGNMENT_TARGET);
    }
    if (assignments.existsOverlappingForUnit(
        companyId, request.unitId(), request.fromDate(), effectiveEnd, exceptId)) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_ASSIGNMENT_OVERLAP);
    }
  }

  private void validateEmployeeTarget(
      UUID companyId, ShiftAssignmentRequest request, LocalDate effectiveEnd, UUID exceptId) {
    if (request.employeeId() == null || request.unitId() != null) {
      throw new BusinessException(AttendanceErrorCode.INVALID_ASSIGNMENT_TARGET);
    }
    boolean belongs =
        employees
            .summary(request.employeeId())
            .filter(emp -> emp.companyId().equals(companyId) && emp.working())
            .isPresent();
    if (!belongs) {
      throw new BusinessException(AttendanceErrorCode.INVALID_ASSIGNMENT_TARGET);
    }
    if (assignments.existsOverlappingForEmployee(
        companyId, request.employeeId(), request.fromDate(), effectiveEnd, exceptId)) {
      throw new BusinessException(AttendanceErrorCode.SHIFT_ASSIGNMENT_OVERLAP);
    }
  }

  private List<ShiftAssignmentResponse> mapResponses(UUID companyId, List<ShiftAssignment> items) {
    if (items.isEmpty()) {
      return List.of();
    }
    Map<UUID, String> shiftNames =
        shifts
            .findAllById(
                items.stream().map(ShiftAssignment::getShiftId).collect(Collectors.toSet()))
            .stream()
            .collect(Collectors.toMap(Shift::getId, Shift::getName));
    Map<UUID, String> empNames =
        employees.activeEmployees(companyId).stream()
            .collect(Collectors.toMap(EmployeeSummary::id, EmployeeSummary::fullName, (a, b) -> a));
    Function<ShiftAssignment, ShiftAssignmentResponse> toDto =
        a ->
            new ShiftAssignmentResponse(
                a.getId(),
                a.getCompanyId(),
                a.getShiftId(),
                shiftNames.getOrDefault(a.getShiftId(), ""),
                a.getTargetType(),
                a.getUnitId(),
                a.getEmployeeId(),
                a.getEmployeeId() == null ? null : empNames.get(a.getEmployeeId()),
                a.getFromDate(),
                a.getToDate(),
                a.getVersion());
    return items.stream().map(toDto).toList();
  }

  private ShiftAssignment load(UUID id) {
    return assignments
        .findById(id)
        .orElseThrow(
            () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Shift assignment not found"));
  }

  private void lockCompanyOrThrow(UUID companyId) {
    if (!organization.lockCompany(companyId)) {
      throw new BusinessException(CommonErrorCode.NOT_FOUND, "Company not found");
    }
  }
}
