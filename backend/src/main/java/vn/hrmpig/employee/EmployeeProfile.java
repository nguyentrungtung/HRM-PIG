package vn.hrmpig.employee;

import java.util.UUID;

/**
 * What other modules need to know about one employee to route approvals (TASK-026).
 *
 * @param id record id
 * @param companyId company
 * @param unitId unit
 * @param fullName full name
 * @param accountId linked login account, or {@code null}
 * @param managerId direct manager, or {@code null} (Q1: then the head of the unit)
 * @param working whether the employee works now (not terminated)
 */
public record EmployeeProfile(
    UUID id,
    UUID companyId,
    UUID unitId,
    String fullName,
    UUID accountId,
    UUID managerId,
    boolean working) {}
