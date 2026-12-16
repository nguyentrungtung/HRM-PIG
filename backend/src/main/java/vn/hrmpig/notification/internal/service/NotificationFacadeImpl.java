package vn.hrmpig.notification.internal.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.notification.NotificationFacade;

/** Delegates {@link NotificationFacade} to internal services. */
@Service
class NotificationFacadeImpl implements NotificationFacade {

  private final NotificationService service;

  NotificationFacadeImpl(NotificationService service) {
    this.service = service;
  }

  @Override
  @Transactional(readOnly = true)
  public long unreadCount(UUID companyId, UUID accountId) {
    return service.unreadCountFor(companyId, accountId);
  }
}
