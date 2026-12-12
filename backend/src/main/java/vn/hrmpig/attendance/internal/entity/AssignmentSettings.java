package vn.hrmpig.attendance.internal.entity;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Value object grouping the fields of a {@link ShiftAssignment}.
 *
 * @param shiftId assigned shift
 * @param targetType UNIT or EMPLOYEE
 * @param unitId target unit (when UNIT)
 * @param employeeId target employee (when EMPLOYEE)
 * @param fromDate inclusive start date
 * @param toDate optional inclusive end date
 */
public record AssignmentSettings(
    UUID shiftId,
    AssignmentTargetType targetType,
    UUID unitId,
    UUID employeeId,
    LocalDate fromDate,
    LocalDate toDate) {}
