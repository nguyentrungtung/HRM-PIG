package vn.hrmpig.document.internal.dto;

import java.time.Instant;
import java.util.UUID;

/** Single version entry of a company library document. */
public record LibraryVersionResponse(
    UUID id,
    UUID documentId,
    int versionNumber,
    String originalName,
    String contentType,
    long sizeBytes,
    boolean previewable,
    UUID uploadedBy,
    Instant uploadedAt) {}
