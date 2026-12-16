package vn.hrmpig.notification;

import java.util.UUID;

/** Public entry point of the notification module (US-17, BR-19). */
public interface NotificationFacade {

  /** Unread in-app notification count of {@code accountId} inside {@code companyId}. */
  long unreadCount(UUID companyId, UUID accountId);
}
