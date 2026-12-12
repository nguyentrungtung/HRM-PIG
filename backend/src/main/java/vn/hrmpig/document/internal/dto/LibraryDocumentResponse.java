package vn.hrmpig.document.internal.dto;

import java.time.Instant;
import java.util.UUID;

/** Library document summary returned for folder listing, search, and trash. */
public record LibraryDocumentResponse(
    UUID id,
    UUID companyId,
    UUID folderId,
    String folderName,
    String name,
    int currentVersion,
    String contentType,
    long sizeBytes,
    boolean previewable,
    UUID uploadedBy,
    Instant uploadedAt,
    Instant deletedAt) {}
