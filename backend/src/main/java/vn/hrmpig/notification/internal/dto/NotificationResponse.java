package vn.hrmpig.notification.internal.dto;

import java.time.Instant;
import java.util.UUID;
import vn.hrmpig.notification.internal.entity.NotificationKind;

/** One in-app notification row (US-16, US-17). */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record NotificationResponse(
    UUID id,
    NotificationKind kind,
    String title,
    String body,
    String link,
    UUID referenceId,
    UUID announcementId,
    Instant readAt,
    Instant createdAt) {}
