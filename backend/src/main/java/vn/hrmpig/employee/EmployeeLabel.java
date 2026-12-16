package vn.hrmpig.employee;

import java.util.UUID;

/**
 * Display label of an employee for audit log rendering (TASK-025).
 *
 * @param id employee id
 * @param code employee code
 * @param fullName full name
 */
public record EmployeeLabel(UUID id, String code, String fullName) {}
