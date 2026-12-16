package vn.hrmpig.notification.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;

/** Detailed view of an internal announcement with sanitized content and attachments. */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record AnnouncementDetailResponse(
    UUID id,
    String title,
    String content,
    AnnouncementTargetType targetType,
    UUID targetUnitId,
    String targetUnitName,
    String authorName,
    Instant publishedAt,
    int recipientCount,
    int readCount,
    Instant readAt,
    List<AnnouncementAttachmentResponse> attachments) {}
