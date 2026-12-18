package vn.hrmpig.notification.internal.service;

import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailParseException;
import org.springframework.mail.MailPreparationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.notification.internal.entity.Notification;
import vn.hrmpig.notification.internal.repository.NotificationRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Sends one notification e-mail per outbox event after commit (AC2). Binds tenant filters and
 * PostgreSQL RLS to the active listener transaction via {@link TenantSessions#apply} without
 * borrowing extra connections, skips permanent address/preparation errors, and lets transient SMTP
 * failures propagate for retry.
 */
@Component
class NotificationEmailListener {

  private static final Logger LOG = LoggerFactory.getLogger(NotificationEmailListener.class);

  private final NotificationRepository notifications;
  private final NotificationService notificationService;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final ObjectProvider<JavaMailSender> mailSender;
  private final EntityManager entityManager;
  private final TransactionTemplate readOnlyTx;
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
      EntityManager entityManager,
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
    this.entityManager = entityManager;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
    this.writeTx = new TransactionTemplate(txManager);
    this.clock = clock;
    this.mailFrom = mailFrom;
    this.publicUrl = publicUrl;
  }

  @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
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
        tenant.callAs(
            context,
            () ->
                readOnlyTx.execute(status -> {
                  TenantSessions.apply(entityManager, context);
                  return loadPending(event.notificationIds());
                }));
    if (pending == null || pending.isEmpty()) {
      return;
    }
    for (PendingMail item : pending) {
      sendOne(sender, context, item);
    }
  }

  private void sendOne(JavaMailSender sender, TenantContext context, PendingMail item) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(mailFrom);
    message.setTo(item.to());
    message.setSubject(item.subject());
    message.setText(item.body());
    try {
      sender.send(message);
    } catch (MailParseException | MailPreparationException ex) {
      LOG.warn("Skipping invalid notification e-mail notificationId={}", item.id(), ex);
      return;
    }
    tenant.runAs(
        context,
        () ->
            writeTx.executeWithoutResult(status -> {
              TenantSessions.apply(entityManager, context);
              notificationService.markEmailSent(item.id(), clock.instant());
            }));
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
