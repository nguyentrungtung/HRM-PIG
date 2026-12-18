package vn.hrmpig.advance.internal.service;

import jakarta.persistence.EntityManager;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.repository.AdvanceRepository;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.shared.tenant.TenantSessions;

/**
 * Sends advance notification e-mails after commit (CONFIRMED 2026-12-13: need disbursement,
 * disbursed, returned, settled). Runs outbox-backed via {@link ApplicationModuleListener}.
 */
@Component
class AdvanceMailer {

  private static final Logger LOG = LoggerFactory.getLogger(AdvanceMailer.class);

  private final AdvanceRepository advances;
  private final IdentityFacade identity;
  private final OrganizationFacade orgs;
  private final CurrentTenant tenant;
  private final ObjectProvider<JavaMailSender> mailSender;
  private final EntityManager entityManager;
  private final TransactionTemplate readOnlyTx;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  AdvanceMailer(
      AdvanceRepository advances,
      IdentityFacade identity,
      OrganizationFacade orgs,
      CurrentTenant tenant,
      ObjectProvider<JavaMailSender> mailSender,
      EntityManager entityManager,
      PlatformTransactionManager txManager) {
    this.advances = advances;
    this.identity = identity;
    this.orgs = orgs;
    this.tenant = tenant;
    this.mailSender = mailSender;
    this.entityManager = entityManager;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
  }

  @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
  void on(AdvanceNotificationEvent event) {
    TenantContext context = TenantContext.companies(orgs.groupId(), Set.of(event.companyId()));
    EmailPayload payload =
        tenant.callAs(
            context,
            () ->
                readOnlyTx.execute(status -> {
                  TenantSessions.apply(entityManager, context);
                  return buildPayload(event);
                }));
    if (payload == null || payload.to().isEmpty()) {
      return;
    }
    JavaMailSender sender = mailSender.getIfAvailable();
    if (sender == null) {
      return;
    }
    try {
      SimpleMailMessage msg = new SimpleMailMessage();
      msg.setTo(payload.to().toArray(String[]::new));
      msg.setSubject(payload.subject());
      msg.setText(payload.body());
      sender.send(msg);
    } catch (RuntimeException ex) {
      LOG.warn("Advance email failed advanceId={} kind={}", event.advanceId(), event.kind(), ex);
    }
  }

  private EmailPayload buildPayload(AdvanceNotificationEvent event) {
    Advance a = advances.findById(event.advanceId()).orElse(null);
    if (a == null) {
      return null;
    }
    return switch (event.kind()) {
      case NEED_DISBURSEMENT ->
          new EmailPayload(
              identity.companyAdvanceHrEmails(a.getCompanyId()),
              "Tạm ứng cần chi: " + a.getCode(),
              "Đề nghị tạm ứng "
                  + a.getCode()
                  + " của "
                  + a.getSubmitterName()
                  + " ("
                  + formatVnd(a.getRequestedAmount())
                  + ") đã được duyệt và đang chờ chi.");
      case DISBURSED ->
          submitterEmail(
              a,
              "Tạm ứng đã chi: " + a.getCode(),
              "Khoản tạm ứng "
                  + a.getCode()
                  + " đã được chi "
                  + formatVnd(a.getDisbursedAmount())
                  + " ngày "
                  + a.getDisbursedDate()
                  + ". Hạn quyết toán: "
                  + a.getSettlementDueDate()
                  + ".");
      case RETURNED ->
          submitterEmail(
              a,
              "Quyết toán tạm ứng bị trả về: " + a.getCode(),
              "Quyết toán khoản tạm ứng "
                  + a.getCode()
                  + " bị trả về với lý do: "
                  + a.getReturnReason());
      case SETTLED ->
          submitterEmail(
              a,
              "Đã xác nhận quyết toán tạm ứng: " + a.getCode(),
              "Khoản tạm ứng "
                  + a.getCode()
                  + " đã được xác nhận quyết toán. Tổng chi: "
                  + formatVnd(a.getTotalSpent())
                  + ".");
    };
  }

  private EmailPayload submitterEmail(Advance a, String subject, String body) {
    return identity
        .emailByAccountId(a.getSubmitterAccountId())
        .map(email -> new EmailPayload(List.of(email), subject, body))
        .orElse(null);
  }

  private static String formatVnd(Long amount) {
    if (amount == null) {
      return "0 đ";
    }
    return NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amount) + " đ";
  }

  private record EmailPayload(List<String> to, String subject, String body) {}
}
