package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Published when HR records or updates an employee's last working day (FR-56, US-47, TASK-072).
 *
 * @param groupId tenant group
 * @param companyId company
 * @param employeeId employee record id
 * @param unitId primary unit id
 * @param fullName employee full name
 * @param leavingOn declared last working day
 * @param reason leaving reason
 */
public record EmployeeLeavingRecorded(
    UUID groupId,
    UUID companyId,
    UUID employeeId,
    UUID unitId,
    String fullName,
    LocalDate leavingOn,
    String reason) {}
