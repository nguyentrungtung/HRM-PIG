package vn.hrmpig.notification.internal.dto;

import java.util.UUID;

/** Uploaded attachment metadata returned to and from announcement endpoints. */
public record AnnouncementAttachmentResponse(
    UUID attachmentId, String originalName, String contentType, long sizeBytes) {}
