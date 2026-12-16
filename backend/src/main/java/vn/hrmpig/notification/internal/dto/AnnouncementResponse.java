package vn.hrmpig.notification.internal.dto;

import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.notification.internal.entity.AnnouncementTargetType;

/** Summary row of an internal announcement (US-17). */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record AnnouncementResponse(
    UUID id,
    String title,
    AnnouncementTargetType targetType,
    UUID targetUnitId,
    String targetUnitName,
    String authorName,
    Instant publishedAt,
    int recipientCount,
    int readCount,
    Instant readAt) {}
