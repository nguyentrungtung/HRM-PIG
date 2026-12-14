package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.internal.entity.AssignmentKind;
import vn.hrmpig.employee.internal.entity.AssignmentStatus;

/**
 * One row of an employee's work history.
 *
 * @param id row id
 * @param employeeId the employee
 * @param kind main post or concurrent post
 * @param unitId the unit
 * @param unitName its name, null when the caller cannot see the unit
 * @param jobTitle the title
 * @param managerId the direct manager, may be null
 * @param startDate first day
 * @param endDate last day, null when open
 * @param status on today, from the dates
 * @param version optimistic-lock version
 */
public record AssignmentResponse(
    UUID id,
    UUID employeeId,
    AssignmentKind kind,
    UUID unitId,
    String unitName,
    String jobTitle,
    UUID managerId,
    LocalDate startDate,
    LocalDate endDate,
    AssignmentStatus status,
    long version) {}
