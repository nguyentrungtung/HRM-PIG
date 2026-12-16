package vn.hrmpig.employee.internal.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Original identifying payload serialized to JSON and encrypted into {@code emp_reidentification}.
 */
public record ReidentificationPayload(
    String fullName,
    LocalDate dateOfBirth,
    String nationalId,
    String phone,
    String email,
    String address,
    String taxCode,
    String socialInsuranceNo,
    String bankAccount,
    String bankName,
    EmergencyContactDto emergencyContact,
    List<DependentDto> dependents,
    UUID accountId) {}
