package vn.hrmpig.advance.internal.dto;

import java.util.UUID;

/** Stored receipt attachment metadata. */
public record AdvanceReceiptResponse(
    UUID attachmentId, String originalName, String contentType, long sizeBytes) {}
