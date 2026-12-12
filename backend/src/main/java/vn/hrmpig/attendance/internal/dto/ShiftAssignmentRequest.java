package vn.hrmpig.attendance.internal.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.attendance.internal.entity.AssignmentTargetType;

/**
 * Payload to create or update a shift assignment (US-19, BR-14).
 *
 * @param shiftId shift id
 * @param targetType UNIT or EMPLOYEE
 * @param unitId target unit (required when UNIT)
 * @param employeeId target employee (required when EMPLOYEE)
 * @param fromDate inclusive start date
 * @param toDate optional inclusive end date
 * @param version optimistic-lock version (required on update)
 */
public record ShiftAssignmentRequest(
    @NotNull UUID shiftId,
    @NotNull AssignmentTargetType targetType,
    UUID unitId,
    UUID employeeId,
    @NotNull LocalDate fromDate,
    LocalDate toDate,
    Long version) {}
