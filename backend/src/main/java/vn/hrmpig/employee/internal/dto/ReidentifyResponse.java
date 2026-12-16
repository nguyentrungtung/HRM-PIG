package vn.hrmpig.employee.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Decrypted original identity returned to a Data Admin for 5 minutes without file export (US-52
 * AC2, ADR-0015).
 */
public record ReidentifyResponse(
    UUID employeeId,
    String code,
    String pseudonym,
    UUID companyId,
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
    Instant pseudonymizedAt,
    Instant expiresAt,
    int ttlSeconds) {}
