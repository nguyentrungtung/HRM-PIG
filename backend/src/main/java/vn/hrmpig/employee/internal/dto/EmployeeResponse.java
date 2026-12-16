package vn.hrmpig.employee.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import vn.hrmpig.employee.EmployeeStatus;
import vn.hrmpig.employee.Gender;

/**
 * One record (US-02, US-05). Sensitive fields are masked ({@code ********1234}) unless the caller
 * may see them or it is their own record; {@code sensitiveMasked} says which.
 *
 * @param id record id
 * @param code employee code (BR-04)
 * @param companyId company
 * @param unitId unit
 * @param fullName full name
 * @param dateOfBirth date of birth
 * @param gender gender
 * @param nationalId CCCD, maybe masked
 * @param phone phone
 * @param email e-mail
 * @param hireDate hire date
 * @param jobTitle job title
 * @param attendanceCode optional timekeeper code (US-21)
 * @param managerId direct manager, or null
 * @param managerName full name of the direct manager, or null
 * @param address address
 * @param taxCode tax code, maybe masked
 * @param socialInsuranceNo social insurance number, maybe masked
 * @param bankAccount bank account, maybe masked
 * @param bankName bank
 * @param emergencyContact emergency contact, or null
 * @param dependents dependents (tax codes maybe masked)
 * @param education education
 * @param status working state
 * @param accountId linked login account, or null
 * @param sensitiveMasked whether sensitive fields are masked
 * @param version optimistic-lock version
 * @param leavingOn last working day once leaving is recorded, else null (TASK-023)
 * @param leavingReason why the employee leaves, else null
 * @param customValues custom field values by field id (US-03), hidden fields included
 * @param pseudonym PSN code once pseudonymized, else null (US-52)
 * @param pseudonymizedAt timestamp when pseudonymized, else null (US-52)
 */
public record EmployeeResponse(
    UUID id,
    String code,
    UUID companyId,
    UUID unitId,
    String fullName,
    LocalDate dateOfBirth,
    Gender gender,
    String nationalId,
    String phone,
    String email,
    LocalDate hireDate,
    String jobTitle,
    String attendanceCode,
    UUID managerId,
    String managerName,
    String address,
    String taxCode,
    String socialInsuranceNo,
    String bankAccount,
    String bankName,
    EmergencyContactDto emergencyContact,
    List<DependentDto> dependents,
    List<EducationDto> education,
    EmployeeStatus status,
    UUID accountId,
    boolean sensitiveMasked,
    long version,
    Map<String, String> customValues,
    LocalDate leavingOn,
    String leavingReason,
    String pseudonym,
    Instant pseudonymizedAt) {}
