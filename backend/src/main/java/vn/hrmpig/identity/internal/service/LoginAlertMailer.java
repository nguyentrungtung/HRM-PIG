package vn.hrmpig.identity.internal.service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * E-mails the owner when the account signs in from a new browser (BR-40, TASK-023 AC3). Sent after
 * the sign-in commits; a mail failure is logged and dropped (Q9): it never blocks the sign-in and
 * is not retried, since a late alert is of little use.
 */
@Component
class LoginAlertMailer {

  private static final Logger log = LoggerFactory.getLogger(LoginAlertMailer.class);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  private final JavaMailSender mail;
  private final InvitationMailer.MailProperties properties;
  private final AccountRepository accounts;

  LoginAlertMailer(
      JavaMailSender mail, InvitationMailer.MailProperties properties, AccountRepository accounts) {
    this.mail = mail;
    this.properties = properties;
    this.accounts = accounts;
  }

  @ApplicationModuleListener
  void on(NewDeviceLogin event) {
    Account account = accounts.findById(event.accountId()).orElse(null);
    if (account == null) {
      return;
    }
    UserAgents.Described browser = UserAgents.describe(event.userAgent());
    send(
        account,
        "Đăng nhập HRM từ thiết bị mới",
        """
        Xin chào,

        Tài khoản HRM %s vừa đăng nhập từ một trình duyệt chưa từng dùng:

        - Thời điểm: %s (giờ Việt Nam)
        - Địa chỉ IP: %s
        - Trình duyệt: %s trên %s

        Nếu đó là bạn, không cần làm gì thêm.
        Nếu không phải bạn, hãy đổi mật khẩu ngay và đăng xuất các phiên lạ tại:
        %s/me/sessions
        """
            .formatted(
                account.getEmail(),
                TIME.format(event.at().atZone(VN_ZONE)),
                event.ip(),
                browser.browser(),
                browser.os(),
                properties.publicUrl()),
        "login alert");
  }

  /** E-mails the owner after a password change commits (SEC-20, TASK-078 AC1, AC2). */
  @ApplicationModuleListener
  void on(PasswordChanged event) {
    Account account = accounts.findById(event.accountId()).orElse(null);
    if (account == null) {
      return;
    }
    String text =
        ("Xin chào,\n\nMật khẩu tài khoản HRM %s vừa được thay đổi lúc %s (giờ Việt Nam).\n\n"
                + "Nếu đó là bạn, không cần làm gì thêm.\n"
                + "Nếu không phải bạn, hãy kiểm tra phiên đăng nhập và liên hệ quản trị tại:\n"
                + "%s/me/sessions\n")
            .formatted(
                account.getEmail(),
                TIME.format(event.at().atZone(VN_ZONE)),
                properties.publicUrl());
    send(account, "Mật khẩu tài khoản HRM đã được thay đổi", text, "password change alert");
  }

  private void send(Account account, String subject, String text, String label) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(account.getEmail());
    message.setSubject(subject);
    message.setText(text);
    try {
      mail.send(message);
    } catch (MailException e) {
      log.warn("{} not sent accountId={}: {}", label, account.getId(), e.getMessage());
    }
  }
}
