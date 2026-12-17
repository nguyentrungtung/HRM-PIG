package vn.hrmpig.correspondence.internal.dto;

import java.util.UUID;

/** Stored correspondence attachment metadata returned after upload. */
public record CorrespondenceAttachmentResponse(
    UUID id, String originalName, String contentType, long sizeBytes) {}
