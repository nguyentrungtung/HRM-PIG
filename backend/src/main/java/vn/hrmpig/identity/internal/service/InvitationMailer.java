package vn.hrmpig.identity.internal.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * Sends the activation e-mail after the account is committed, creating its link in the same
 * transaction. A failure rolls the link back and leaves the event incomplete in the outbox; it is
 * sent again later (ADR-0005). Accounts no longer pending get no e-mail.
 */
@Component
@EnableConfigurationProperties(InvitationMailer.MailProperties.class)
class InvitationMailer {

  private final JavaMailSender mail;
  private final MailProperties properties;
  private final AccountRepository accounts;
  private final Invitations invitations;

  InvitationMailer(
      JavaMailSender mail,
      MailProperties properties,
      AccountRepository accounts,
      Invitations invitations) {
    this.mail = mail;
    this.properties = properties;
    this.accounts = accounts;
    this.invitations = invitations;
  }

  @ApplicationModuleListener
  void on(AccountInvited event) {
    Account account = accounts.findById(event.accountId()).orElse(null);
    if (account == null || account.getStatus() != AccountStatus.PENDING) {
      return;
    }
    String token = invitations.issue(account);
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(account.getEmail());
    message.setSubject("Kích hoạt tài khoản HRM");
    message.setText(
        """
        Xin chào,

        Tài khoản HRM của bạn đã được tạo cho %s.
        Mở liên kết sau để đặt mật khẩu và kích hoạt tài khoản (hiệu lực 72 giờ, dùng một lần):

        %s/kich-hoat?token=%s

        Nếu bạn không mong đợi email này, hãy bỏ qua nó.
        """
            .formatted(account.getEmail(), properties.publicUrl(), token));
    mail.send(message);
  }

  /**
   * Where e-mails come from and where their links point.
   *
   * @param publicUrl base URL of the web app
   * @param mailFrom sender address
   */
  @ConfigurationProperties("app.identity")
  record MailProperties(String publicUrl, String mailFrom) {}
}
