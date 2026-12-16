package vn.hrmpig.employee;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Published when an employee record transitions to {@link EmployeeStatus#TERMINATED} after the last
 * working day (BR-41, TASK-072).
 *
 * @param groupId tenant group
 * @param companyId company
 * @param employeeId employee record id
 * @param terminatedOn effective termination date
 */
public record EmployeeTerminated(
    UUID groupId, UUID companyId, UUID employeeId, LocalDate terminatedOn) {}
