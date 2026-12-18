package vn.hrmpig.identity.internal.service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;
import vn.hrmpig.identity.internal.repository.AccountRepository;

/**
 * E-mails the owner when the account signs in from a new browser (BR-40, TASK-023 AC3) or changes
 * password (SEC-20, TASK-078). Reads the account in a short read-only transaction and executes
 * blocking SMTP I/O outside any DB transaction; a mail failure is logged and dropped.
 */
@Component
class LoginAlertMailer {

  private static final Logger log = LoggerFactory.getLogger(LoginAlertMailer.class);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

  private final JavaMailSender mail;
  private final InvitationMailer.MailProperties properties;
  private final AccountRepository accounts;
  private final TransactionTemplate readOnlyTx;

  LoginAlertMailer(
      JavaMailSender mail,
      InvitationMailer.MailProperties properties,
      AccountRepository accounts,
      PlatformTransactionManager txManager) {
    this.mail = mail;
    this.properties = properties;
    this.accounts = accounts;
    this.readOnlyTx = new TransactionTemplate(txManager);
    this.readOnlyTx.setReadOnly(true);
  }

  @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
  void on(NewDeviceLogin event) {
    Recipient recipient = findRecipient(event.accountId());
    if (recipient == null) {
      return;
    }
    UserAgents.Described browser = UserAgents.describe(event.userAgent());
    send(
        recipient,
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
                recipient.email(),
                TIME.format(event.at().atZone(VN_ZONE)),
                event.ip(),
                browser.browser(),
                browser.os(),
                properties.publicUrl()),
        "login alert");
  }

  /** E-mails the owner after a password change commits (SEC-20, TASK-078 AC1, AC2). */
  @ApplicationModuleListener(propagation = Propagation.NOT_SUPPORTED)
  void on(PasswordChanged event) {
    Recipient recipient = findRecipient(event.accountId());
    if (recipient == null) {
      return;
    }
    String text =
        ("Xin chào,\n\nMật khẩu tài khoản HRM %s vừa được thay đổi lúc %s (giờ Việt Nam).\n\n"
                + "Nếu đó là bạn, không cần làm gì thêm.\n"
                + "Nếu không phải bạn, hãy kiểm tra phiên đăng nhập và liên hệ quản trị tại:\n"
                + "%s/me/sessions\n")
            .formatted(
                recipient.email(), TIME.format(event.at().atZone(VN_ZONE)), properties.publicUrl());
    send(recipient, "Mật khẩu tài khoản HRM đã được thay đổi", text, "password change alert");
  }

  private Recipient findRecipient(UUID accountId) {
    return readOnlyTx.execute(status ->
        accounts.findById(accountId).map(a -> new Recipient(a.getId(), a.getEmail())).orElse(null));
  }

  private void send(Recipient recipient, String subject, String text, String label) {
    SimpleMailMessage message = new SimpleMailMessage();
    message.setFrom(properties.mailFrom());
    message.setTo(recipient.email());
    message.setSubject(subject);
    message.setText(text);
    try {
      mail.send(message);
    } catch (MailException e) {
      log.warn("{} not sent accountId={}: {}", label, recipient.accountId(), e.getMessage());
    }
  }

  private record Recipient(UUID accountId, String email) {}
}
