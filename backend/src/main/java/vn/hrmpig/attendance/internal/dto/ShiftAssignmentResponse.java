package vn.hrmpig.attendance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;

/**
 * Shift assignment response (US-19).
 *
 * @param id assignment id
 * @param companyId company
 * @param shiftId shift id
 * @param shiftName shift display name
 * @param targetType UNIT or EMPLOYEE
 * @param unitId target unit (if UNIT)
 * @param employeeId target employee (if EMPLOYEE)
 * @param employeeName target employee name (if EMPLOYEE)
 * @param fromDate inclusive start date
 * @param toDate inclusive end date, or {@code null}
 * @param version optimistic-lock version
 */
public record ShiftAssignmentResponse(
    UUID id,
    UUID companyId,
    UUID shiftId,
    String shiftName,
    AssignmentTargetType targetType,
    UUID unitId,
    UUID employeeId,
    String employeeName,
    LocalDate fromDate,
    LocalDate toDate,
    long version) {}
