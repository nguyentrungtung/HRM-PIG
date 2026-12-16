package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Published when a new employee record is created (US-46, TASK-072).
 *
 * @param groupId tenant group
 * @param companyId company
 * @param employeeId employee record id
 * @param unitId primary unit id
 * @param fullName employee full name
 * @param hireDate hire date
 */
public record EmployeeHired(
    UUID groupId,
    UUID companyId,
    UUID employeeId,
    UUID unitId,
    String fullName,
    LocalDate hireDate) {}
