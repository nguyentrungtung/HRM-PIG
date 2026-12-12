package vn.hrmpig.document;

import java.time.LocalDate;
import java.util.UUID;

/** Domain event published when an employee document enters the 30-day expiry notice window. */
public record DocumentExpiring(
    UUID documentId,
    UUID groupId,
    UUID companyId,
    UUID employeeId,
    String documentTypeName,
    String originalName,
    LocalDate expiresAt,
    long daysRemaining) {}
