package vn.hrmpig.notification.internal.service;

import jakarta.persistence.EntityManager;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.entity.NotificationKind;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.payroll.PayrollFacade;
import vn.hrmpig.payroll.PayrollRunClosed;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Listens to {@link PayrollRunClosed} outbox events and notifies every employee with a payslip
 * without including any salary figures (BR-30, AC10, US-36).
 */
@Component
class PayrollNotificationListener {

  private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");

  private final NotificationService notifications;
  private final PayrollFacade payroll;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final EntityManager entityManager;

  PayrollNotificationListener(
      NotificationService notifications,
      PayrollFacade payroll,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      EntityManager entityManager) {
    this.notifications = notifications;
    this.payroll = payroll;
    this.orgs = orgs;
    this.tenant = tenant;
    this.entityManager = entityManager;
  }

  @ApplicationModuleListener
  void on(PayrollRunClosed event) {
    UUID groupId = orgs.groupId();
    TenantContext context = TenantContext.companies(groupId, Set.of(event.companyId()));
    tenant.runAs(
        context,
        () -> {
          TenantSessions.apply(entityManager, context);
          List<UUID> recipients =
              payroll.payslipRecipientAccountIds(event.companyId(), event.runId());
          if (recipients.isEmpty()) {
            return;
          }
          String label = formatMonth(event.month());
          notifications.createAndQueueEmails(
              groupId,
              event.companyId(),
              recipients,
              new Notification.Details(
                  NotificationKind.PAYSLIP_PUBLISHED,
                  NotificationService.truncate("Phiếu lương tháng " + label + " đã phát hành", 200),
                  NotificationService.truncate(
                      "Phiếu lương tháng "
                          + label
                          + " của bạn đã sẵn sàng. Vui lòng đăng nhập ứng dụng để xem chi tiết.",
                      500),
                  "/my-payslips?month=" + event.month(),
                  event.runId(),
                  null));
        });
  }

  private static String formatMonth(String month) {
    try {
      return MONTH_LABEL.format(YearMonth.parse(month));
    } catch (RuntimeException ex) {
      return month;
    }
  }
}
