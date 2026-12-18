package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.annotation.Propagation;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.support.RecordingTransactionManager;

class MailerTransactionBoundaryTest {

  @Test
  void allMailerListenersUseNotSupportedAndSendOutsideTx() throws Exception {
    List<String> mailerClasses =
        List.of(
            "vn.hrmpig.notification.internal.service.NotificationEmailListener",
            "vn.hrmpig.advance.internal.service.AdvanceMailer",
            "vn.hrmpig.identity.internal.service.InvitationMailer",
            "vn.hrmpig.identity.internal.service.LoginAlertMailer");
    int checked = 0;
    for (String className : mailerClasses) {
      Class<?> clazz = Class.forName(className);
      for (Method method : clazz.getDeclaredMethods()) {
        ApplicationModuleListener listener = method.getAnnotation(ApplicationModuleListener.class);
        if (listener != null) {
          checked++;
          assertThat(listener.propagation())
              .as(className + "#" + method.getName())
              .isEqualTo(Propagation.NOT_SUPPORTED);
        }
      }
    }
    assertThat(checked).isEqualTo(5);

    JavaMailSender mail = mock(JavaMailSender.class);
    AccountRepository accounts = mock(AccountRepository.class);
    RecordingTransactionManager txManager = new RecordingTransactionManager();
    UUID accountId = UUID.randomUUID();
    Account account = mock(Account.class);
    when(account.getId()).thenReturn(accountId);
    when(account.getEmail()).thenReturn("staff@hrm.local");
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              return null;
            })
        .when(mail)
        .send(any(SimpleMailMessage.class));

    LoginAlertMailer alertMailer =
        new LoginAlertMailer(
            mail,
            new InvitationMailer.MailProperties(
                "http://localhost:8081", "HRM <no-reply@hrm.local>"),
            accounts,
            txManager);

    alertMailer.on(new NewDeviceLogin(accountId, Instant.now(), "127.0.0.1", "Mozilla/5.0"));
    alertMailer.on(new PasswordChanged(accountId, Instant.now()));

    assertThat(txManager.events()).containsExactly("begin-ro", "commit", "begin-ro", "commit");
  }

  @Test
  void revokesInvitationTokenAndRethrowsWhenSmtpFails() {
    JavaMailSender mail = mock(JavaMailSender.class);
    AccountRepository accounts = mock(AccountRepository.class);
    Invitations invitations = mock(Invitations.class);
    RecordingTransactionManager txManager = new RecordingTransactionManager();

    UUID accountId = UUID.randomUUID();
    Account account = mock(Account.class);
    when(account.getId()).thenReturn(accountId);
    when(account.getEmail()).thenReturn("invite@hrm.local");
    when(account.getStatus()).thenReturn(AccountStatus.PENDING);
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(invitations.issue(account))
        .thenAnswer(inv -> {
          assertThat(txManager.isActive()).isTrue();
          return "raw-token";
        });
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              throw new MailSendException("SMTP down");
            })
        .when(mail)
        .send(any(SimpleMailMessage.class));
    String expectedHash = OneTimeTokens.hash("raw-token");
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isTrue();
              return null;
            })
        .when(invitations)
        .revokeTokenHash(expectedHash);

    InvitationMailer mailer =
        new InvitationMailer(
            mail,
            new InvitationMailer.MailProperties(
                "http://localhost:8081", "HRM <no-reply@hrm.local>"),
            accounts,
            invitations,
            txManager);

    assertThatThrownBy(() -> mailer.on(new AccountInvited(accountId)))
        .isInstanceOf(MailSendException.class);

    verify(invitations).revokeTokenHash(expectedHash);
    assertThat(txManager.events()).containsExactly("begin-rw", "commit", "begin-rw", "commit");
  }

  @Test
  void invitationMailerSendsOutsideTxAndDoesNotRevokeOnSuccess() {
    JavaMailSender mail = mock(JavaMailSender.class);
    AccountRepository accounts = mock(AccountRepository.class);
    Invitations invitations = mock(Invitations.class);
    RecordingTransactionManager txManager = new RecordingTransactionManager();
    UUID accountId = pendingAccount(accounts, invitations, "ok@hrm.local");
    doAnswer(
            inv -> {
              assertThat(txManager.isActive()).isFalse();
              return null;
            })
        .when(mail)
        .send(any(SimpleMailMessage.class));

    InvitationMailer mailer =
        new InvitationMailer(
            mail,
            new InvitationMailer.MailProperties(
                "http://localhost:8081", "HRM <no-reply@hrm.local>"),
            accounts,
            invitations,
            txManager);

    mailer.on(new AccountInvited(accountId));

    verify(invitations, never()).revokeTokenHash(any());
    assertThat(txManager.events()).containsExactly("begin-rw", "commit");
  }

  private static UUID pendingAccount(
      AccountRepository accounts, Invitations invitations, String email) {
    UUID accountId = UUID.randomUUID();
    Account account = mock(Account.class);
    when(account.getId()).thenReturn(accountId);
    when(account.getEmail()).thenReturn(email);
    when(account.getStatus()).thenReturn(AccountStatus.PENDING);
    when(accounts.findById(accountId)).thenReturn(Optional.of(account));
    when(invitations.issue(account)).thenReturn("raw-token");
    return accountId;
  }
}
