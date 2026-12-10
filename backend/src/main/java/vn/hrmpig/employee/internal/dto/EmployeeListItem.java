package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.employee.EmployeeStatus;

/**
 * A row of the employee list; never carries sensitive fields.
 *
 * @param id record id
 * @param code employee code
 * @param fullName full name
 * @param companyId company
 * @param unitId unit
 * @param jobTitle job title
 * @param email e-mail
 * @param phone phone
 * @param hireDate hire date
 * @param status working state
 */
public record EmployeeListItem(
    UUID id,
    String code,
    String fullName,
    UUID companyId,
    UUID unitId,
    String jobTitle,
    String email,
    String phone,
    LocalDate hireDate,
    EmployeeStatus status) {}
