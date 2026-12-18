package vn.hrmpig.identity.internal.service;

import java.util.UUID;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * Sends the activation e-mail after the account is committed, keeping blocking SMTP I/O outside DB
 * transactions. Issues the one-time link in a short transaction, sends over SMTP outside TX, and
 * revokes the link in a compensating transaction before rethrowing so Spring Modulith keeps the
 * event in {@code event_publication} for retry (ADR-0005).
 */
@Component
@EnableConfigurationProperties(InvitationMailer.MailProperties.class)
class InvitationMailer {

  private final JavaMailSender mail;
  private final MailProperties properties;
  private final AccountRepository accounts;
  private final Invitations invitations;
  private final TransactionTemplate writeTx;

  InvitationMailer(
      JavaMailSender mail,
      MailProperties properties,
      AccountRepository accounts,
      Invitations invitations,
      PlatformTransactionManager txManager) {
    this.mail = mail;
    this.properties = properties;
    this.accounts = accounts;
    this.invitations = invitations;
    this.writeTx = new TransactionTemplate(txManager);
  }

  @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
  void on(AccountInvited event) {
    IssuedInvite issued =
        writeTx.execute(status -> {
          Account account = accounts.findById(event.accountId()).orElse(null);
          if (account == null || account.getStatus() != AccountStatus.PENDING) {
            return null;
          }
          return new IssuedInvite(account.getId(), account.getEmail(), invitations.issue(account));
        });
    if (issued == null) {
      return;
    }
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(issued.email());
    message.setSubject("Kích hoạt tài khoản HRM");
    message.setText(
        """
        Xin chào,

        Tài khoản HRM của bạn đã được tạo cho %s.
        Mở liên kết sau để đặt mật khẩu và kích hoạt tài khoản (hiệu lực 72 giờ, dùng một lần):

        %s/activate?token=%s

        Nếu bạn không mong đợi email này, hãy bỏ qua nó.
        """
            .formatted(issued.email(), properties.publicUrl(), issued.token()));
    try {
      mail.send(message);
    } catch (RuntimeException ex) {
      revokeQuietly(issued.accountId(), ex);
      throw ex;
    }
  }

  private void revokeQuietly(UUID accountId, RuntimeException primary) {
    try {
      writeTx.executeWithoutResult(status -> invitations.revokeByAccountId(accountId));
    } catch (RuntimeException cleanupEx) {
      primary.addSuppressed(cleanupEx);
    }
  }

  private record IssuedInvite(UUID accountId, String email, String token) {}

  /**
   * Where e-mails come from and where their links point.
   *
   * @param publicUrl base URL of the web app
   * @param mailFrom sender address
   */
  @ConfigurationProperties("app.identity")
  record MailProperties(String publicUrl, String mailFrom) {}
}
