package vn.hrmpig.employee;

import java.util.UUID;

/**
 * Published when HR cancels a previously recorded leaving before termination takes effect
 * (TASK-072).
 *
 * @param groupId tenant group
 * @param companyId company
 * @param employeeId employee record id
 */
public record EmployeeLeavingCancelled(UUID groupId, UUID companyId, UUID employeeId) {}
