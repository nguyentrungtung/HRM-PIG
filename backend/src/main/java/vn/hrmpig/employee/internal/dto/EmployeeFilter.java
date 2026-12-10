package vn.hrmpig.employee.internal.dto;

import java.util.UUID;
import vn.hrmpig.employee.EmployeeStatus;

/**
 * Filters of the employee list; every one is optional.
 *
 * @param companyId only this company
 * @param unitId this unit and its sub-units
 * @param status working state
 * @param q part of the name or code, case-insensitive
 */
public record EmployeeFilter(UUID companyId, UUID unitId, EmployeeStatus status, String q) {}
