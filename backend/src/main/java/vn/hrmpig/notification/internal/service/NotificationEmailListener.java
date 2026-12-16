package vn.hrmpig.notification.internal.service;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.repository.NotificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;

/**
 * Sends notification e-mails after commit (AC2). Marks each notification {@code email_sent_at} in
 * its own short transaction after SMTP succeeds, and lets SMTP exceptions propagate so Spring
 * Modulith's outbox retries only unsent recipients.
 */
@Component
class NotificationEmailListener {

  private final NotificationRepository notifications;
  private final NotificationService notificationService;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final ObjectProvider<JavaMailSender> mailSender;
  private final TransactionTemplate readTx;
  private final TransactionTemplate writeTx;
  private final Clock clock;
  private final String mailFrom;
  private final String publicUrl;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  NotificationEmailListener(
      NotificationRepository notifications,
      NotificationService notificationService,
      IdentityFacade identity,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      ObjectProvider<JavaMailSender> mailSender,
      PlatformTransactionManager txManager,
      Clock clock,
      @Value("${app.identity.mail-from:HRM <no-reply@hrm.local>}") String mailFrom,
      @Value("${app.identity.public-url:http://127.0.0.1:8081}") String publicUrl) {
    this.notifications = notifications;
    this.notificationService = notificationService;
    this.identity = identity;
    this.orgs = orgs;
    this.tenant = tenant;
    this.mailSender = mailSender;
    this.readTx = new TransactionTemplate(txManager);
    this.readTx.setReadOnly(true);
    this.readTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.writeTx = new TransactionTemplate(txManager);
    this.writeTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    this.clock = clock;
    this.mailFrom = mailFrom;
    this.publicUrl = publicUrl;
  }

  @ApplicationModuleListener
  void on(NotificationEmailRequested event) {
    if (event.notificationIds().isEmpty()) {
      return;
    }
    JavaMailSender sender = mailSender.getIfAvailable();
    if (sender == null) {
      return;
    }
    TenantContext context = TenantContext.companies(orgs.groupId(), Set.of(event.companyId()));
    List<PendingMail> pending =
        tenant.callAs(context, () -> readTx.execute(s -> loadPending(event.notificationIds())));
    if (pending == null || pending.isEmpty()) {
      return;
    }
    for (PendingMail item : pending) {
      SimpleMailMessage message = new SimpleMailMessage();
      message.setFrom(mailFrom);
      message.setTo(item.to());
      message.setSubject(item.subject());
      message.setText(item.body());
      sender.send(message);
      tenant.runAs(
          context,
          () ->
              writeTx.executeWithoutResult(
                  s -> notificationService.markEmailSent(item.id(), clock.instant())));
    }
  }

  private List<PendingMail> loadPending(List<UUID> notificationIds) {
    List<Notification> rows = notifications.findByIdInAndEmailSentAtIsNull(notificationIds);
    if (rows.isEmpty()) {
      return List.of();
    }
    Set<UUID> accountIds =
        rows.stream().map(Notification::getRecipientAccountId).collect(Collectors.toSet());
    Map<UUID, String> emails = identity.emailsByAccountIds(accountIds);
    return rows.stream()
        .filter(n -> emails.containsKey(n.getRecipientAccountId()))
        .map(n ->
            new PendingMail(
                n.getId(),
                emails.get(n.getRecipientAccountId()),
                n.getTitle(),
                n.getBody() + "\n\nXem chi tiết: " + publicUrl + n.getLink()))
        .toList();
  }

  private record PendingMail(UUID id, String to, String subject, String body) {}
}
