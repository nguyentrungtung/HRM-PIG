package vn.hrmpig.notification.internal.service;

import jakarta.persistence.EntityManager;
import java.time.format.DateTimeFormatter;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.correspondence.CorrespondenceAssigned;
import vn.hrmpig.correspondence.CorrespondenceFacade;
import vn.hrmpig.correspondence.CorrespondenceOverdue;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Listens to correspondence outbox events and creates in-app + queued e-mail notifications (AC2,
 * AC3). Binds tenant context onto the active listener transaction via {@link TenantSessions#apply}.
 */
@Component
class CorrespondenceNotificationListener {

  private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

  private final NotificationService notifications;
  private final CorrespondenceFacade correspondence;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  CorrespondenceNotificationListener(
      NotificationService notifications,
      CorrespondenceFacade correspondence,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.notifications = notifications;
    this.correspondence = correspondence;
    this.orgs = orgs;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(CorrespondenceAssigned event) {
    dispatch(
        event.companyId(),
        event.assignmentId(),
        event.assigneeAccountId(),
        info ->
            new Notification.Details(
                NotificationKind.CORRESPONDENCE_ASSIGNED,
                NotificationService.truncate(
                    "Công văn đến cần xử lý: " + info.formattedNumber(), 200),
                NotificationService.truncate(
                    info.assignedByName()
                        + " đã chuyển công văn \""
                        + info.subject()
                        + "\" (hạn "
                        + DATE_FMT.format(info.dueDate())
                        + "): "
                        + info.instruction(),
                    500),
                "/correspondence/incoming/" + info.letterId(),
                info.letterId(),
                null));
  }

  @ApplicationModuleListener
  void on(CorrespondenceOverdue event) {
    dispatch(
        event.companyId(),
        event.assignmentId(),
        event.assigneeAccountId(),
        info ->
            new Notification.Details(
                NotificationKind.CORRESPONDENCE_REMINDER,
                NotificationService.truncate(
                    "Nhắc công văn quá hạn: " + info.formattedNumber(), 200),
                NotificationService.truncate(
                    "Công văn \""
                        + info.subject()
                        + "\" đã quá hạn xử lý ("
                        + DATE_FMT.format(info.dueDate())
                        + ").",
                    500),
                "/correspondence/incoming/" + info.letterId(),
                info.letterId(),
                null));
  }

  private void dispatch(
      UUID companyId,
      UUID assignmentId,
      UUID recipientAccountId,
      Function<CorrespondenceFacade.NotificationAssignmentInfo, Notification.Details> details) {
    if (recipientAccountId == null) {
      return;
    }
    UUID groupId = orgs.groupId();
    TenantContext context = TenantContext.companies(groupId, Set.of(companyId));
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          correspondence
              .notificationAssignmentInfo(assignmentId)
              .ifPresent(info ->
                  notifications.createAndQueueEmails(
                      groupId, companyId, Set.of(recipientAccountId), details.apply(info)));
        });
  }
}
