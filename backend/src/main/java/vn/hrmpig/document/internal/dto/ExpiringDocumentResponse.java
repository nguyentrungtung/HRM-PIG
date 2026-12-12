package vn.hrmpig.document.internal.dto;

import java.time.LocalDate;
import java.util.UUID;

/** Expiring employee document row for HR monitoring (US-25). */
public record ExpiringDocumentResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    String employeeCode,
    String employeeName,
    UUID docTypeId,
    String docTypeName,
    boolean sensitive,
    boolean canAccess,
    String originalName,
    LocalDate expiresAt,
    long daysRemaining,
    String expiryStatus) {}
