package vn.hrmpig.document.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Employee document metadata returned for the profile Documents tab. */
public record EmployeeDocumentResponse(
    UUID id,
    UUID companyId,
    UUID employeeId,
    UUID docTypeId,
    String docTypeCode,
    String docTypeName,
    boolean sensitive,
    boolean canAccess,
    boolean previewable,
    String originalName,
    String contentType,
    long sizeBytes,
    LocalDate issuedDate,
    LocalDate expiresAt,
    String expiryStatus,
    Long daysRemaining,
    String note,
    UUID uploadedBy,
    Instant uploadedAt) {}
