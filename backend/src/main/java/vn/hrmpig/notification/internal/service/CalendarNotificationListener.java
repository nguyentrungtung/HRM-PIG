package vn.hrmpig.notification.internal.service;

import jakarta.persistence.EntityManager;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.calendar.EventReminderDue;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Listens to {@link EventReminderDue} from the calendar module and creates in-app + queued e-mail
 * notifications (US-44, FR-54, BR-36).
 */
@Component
class CalendarNotificationListener {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
  private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ISO_LOCAL_DATE;

  private final NotificationService notifications;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  CalendarNotificationListener(
      NotificationService notifications, CurrentTenant tenant, EntityManager entityManager) {
    this.notifications = notifications;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(EventReminderDue event) {
    if (event.recipientAccountIds().isEmpty()) {
      return;
    }
    TenantContext context = TenantContext.companies(event.groupId(), Set.of(event.companyId()));
    ZonedDateTime startVn = ZonedDateTime.ofInstant(event.occurrenceStartAt(), VN_ZONE);
    String locationSuffix =
        event.location() == null || event.location().isBlank() ? "" : " · " + event.location();
    String body =
        NotificationService.truncate(
            "Sự kiện \""
                + event.title()
                + "\" bắt đầu lúc "
                + TIME_FMT.format(startVn)
                + locationSuffix,
            500);
    String link = "/calendar?date=" + DATE_FMT.format(startVn) + "&eventId=" + event.eventId();
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          notifications.createAndQueueEmails(
              event.groupId(),
              event.companyId(),
              event.recipientAccountIds(),
              new Notification.Details(
                  NotificationKind.EVENT_REMINDER,
                  NotificationService.truncate("Nhắc lịch: " + event.title(), 200),
                  body,
                  link,
                  event.eventId(),
                  null));
        });
  }
}
