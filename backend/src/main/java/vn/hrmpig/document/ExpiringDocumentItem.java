package vn.hrmpig.document;

import java.time.LocalDate;
import java.util.UUID;

/** Employee document expiring within a calendar range, for HR calendar visibility (BR-36). */
public record ExpiringDocumentItem(
    UUID documentId,
    UUID employeeId,
    String employeeName,
    UUID unitId,
    UUID accountId,
    String docTypeName,
    String documentName,
    boolean sensitive,
    LocalDate expiresAt) {}
