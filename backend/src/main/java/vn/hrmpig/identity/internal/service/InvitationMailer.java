package vn.hrmpig.identity.internal.service;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

/**
 * Sends the activation e-mail after the account is committed. A failure leaves the event incomplete
 * in the outbox; it is sent again on restart (ADR-0005).
 */
@Component
@EnableConfigurationProperties(InvitationMailer.MailProperties.class)
class InvitationMailer {

  private final JavaMailSender mail;
  private final MailProperties properties;

  InvitationMailer(JavaMailSender mail, MailProperties properties) {
    this.mail = mail;
    this.properties = properties;
  }

  @ApplicationModuleListener
  void on(AccountInvited event) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(event.email());
    message.setSubject("Kích hoạt tài khoản HRM");
    message.setText(
        """
        Xin chào,

        Tài khoản HRM của bạn đã được tạo cho %s.
        Mở liên kết sau để đặt mật khẩu và kích hoạt tài khoản (hiệu lực 72 giờ, dùng một lần):

        %s/kich-hoat?token=%s

        Nếu bạn không mong đợi email này, hãy bỏ qua nó.
        """
            .formatted(event.email(), properties.publicUrl(), event.token()));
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
