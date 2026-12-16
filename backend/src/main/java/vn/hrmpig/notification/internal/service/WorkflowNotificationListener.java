package vn.hrmpig.notification.internal.service;

import jakarta.persistence.EntityManager;
import java.util.Set;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;
import vn.hrmpig.workflow.RequestDecided;
import vn.hrmpig.workflow.RequestStepOverdue;
import vn.hrmpig.workflow.RequestSubmitted;
import vn.hrmpig.workflow.WorkflowFacade;

/**
 * Listens to workflow outbox events and creates in-app + queued e-mail notifications (US-15, US-16,
 * BR-19). Binds tenant context onto the active listener transaction via {@link
 * TenantSessions#apply}.
 */
@Component
class WorkflowNotificationListener {

  private final NotificationService notifications;
  private final WorkflowFacade workflow;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  WorkflowNotificationListener(
      NotificationService notifications,
      WorkflowFacade workflow,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.notifications = notifications;
    this.workflow = workflow;
    this.orgs = orgs;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(RequestSubmitted event) {
    if (event.approverAccountIds().isEmpty()) {
      return;
    }
    runInCompany(
        event.companyId(),
        groupId ->
            workflow
                .notificationRequestInfo(event.requestId())
                .ifPresent(info ->
                    notifications.createAndQueueEmails(
                        groupId,
                        event.companyId(),
                        event.approverAccountIds(),
                        new Notification.Details(
                            NotificationKind.REQUEST_ASSIGNED,
                            NotificationService.truncate(
                                "Đơn mới cần duyệt: " + info.typeName(), 200),
                            NotificationService.truncate(
                                info.submitterName()
                                    + " vừa gửi đơn "
                                    + info.typeName()
                                    + " chờ bạn duyệt.",
                                500),
                            "/requests/" + info.requestId(),
                            info.requestId(),
                            null))));
  }

  @ApplicationModuleListener
  void on(RequestDecided event) {
    if (event.outcome() == RequestDecided.Outcome.CANCELLED
        || event.outcome() == RequestDecided.Outcome.REVOKED) {
      return;
    }
    runInCompany(
        event.companyId(),
        groupId ->
            workflow
                .notificationRequestInfo(event.requestId())
                .ifPresent(info -> handleDecision(groupId, event, info)));
  }

  @ApplicationModuleListener
  void on(RequestStepOverdue event) {
    if (event.approverAccountIds().isEmpty()) {
      return;
    }
    runInCompany(
        event.companyId(),
        groupId ->
            workflow
                .notificationRequestInfo(event.requestId())
                .ifPresent(info ->
                    notifications.createAndQueueEmails(
                        groupId,
                        event.companyId(),
                        event.approverAccountIds(),
                        new Notification.Details(
                            NotificationKind.REQUEST_REMINDER,
                            NotificationService.truncate(
                                "Nhắc duyệt đơn quá hạn: " + info.typeName(), 200),
                            NotificationService.truncate(
                                "Đơn "
                                    + info.typeName()
                                    + " của "
                                    + info.submitterName()
                                    + " đã chờ duyệt "
                                    + event.hoursWaiting()
                                    + " giờ.",
                                500),
                            "/requests/" + info.requestId(),
                            info.requestId(),
                            null))));
  }

  private void handleDecision(
      UUID groupId, RequestDecided event, WorkflowFacade.NotificationRequestInfo info) {
    switch (event.outcome()) {
      case STEP_APPROVED -> {
        if (!event.nextApproverAccountIds().isEmpty()) {
          notifications.createAndQueueEmails(
              groupId,
              event.companyId(),
              event.nextApproverAccountIds(),
              new Notification.Details(
                  NotificationKind.REQUEST_ASSIGNED,
                  NotificationService.truncate("Đơn tới lượt duyệt: " + info.typeName(), 200),
                  NotificationService.truncate(
                      "Đơn "
                          + info.typeName()
                          + " của "
                          + info.submitterName()
                          + " đang chờ bạn duyệt.",
                      500),
                  "/requests/" + info.requestId(),
                  info.requestId(),
                  null));
        }
      }
      case APPROVED ->
          notifications.createAndQueueEmails(
              groupId,
              event.companyId(),
              Set.of(event.submitterAccountId()),
              new Notification.Details(
                  NotificationKind.REQUEST_APPROVED,
                  NotificationService.truncate("Đơn đã được duyệt: " + info.typeName(), 200),
                  NotificationService.truncate(
                      "Đơn " + info.typeName() + " của bạn đã được phê duyệt hoàn tất.", 500),
                  "/requests/" + info.requestId(),
                  info.requestId(),
                  null));
      case REJECTED -> {
        String reason = info.rejectionReason() == null ? "" : " Lý do: " + info.rejectionReason();
        notifications.createAndQueueEmails(
            groupId,
            event.companyId(),
            Set.of(event.submitterAccountId()),
            new Notification.Details(
                NotificationKind.REQUEST_REJECTED,
                NotificationService.truncate("Đơn bị từ chối: " + info.typeName(), 200),
                NotificationService.truncate(
                    "Đơn " + info.typeName() + " bị từ chối." + reason, 500),
                "/requests/" + info.requestId(),
                info.requestId(),
                null));
      }
      default -> {
        // CANCELLED / REVOKED require no workflow notification
      }
    }
  }

  private void runInCompany(UUID companyId, java.util.function.Consumer<UUID> work) {
    UUID groupId = orgs.groupId();
    TenantContext context = TenantContext.companies(groupId, Set.of(companyId));
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          work.accept(groupId);
        });
  }
}
