package vn.hrmpig.notification.internal.service;

import java.util.List;
import java.util.UUID;

/** Internal outbox event requesting e-mail delivery for newly created notifications (AC2). */
public record NotificationEmailRequested(UUID companyId, List<UUID> notificationIds) {}
