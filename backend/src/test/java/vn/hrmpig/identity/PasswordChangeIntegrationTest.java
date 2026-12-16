package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.OneTimeToken;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.OneTimeTokenRepository;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** BR-39 (TASK-023): change password, wrong current password, common password at activation. */
@ExtendWith(OutputCaptureExtension.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class PasswordChangeIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong();
  private static final String PASSWORD =
      "password-change-test-1"; // test-only fixture, kit:allow-secret
  private static final String NEW_PASSWORD = "Hoa-sen-2026"; // test-only fixture, kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private OneTimeTokenRepository tokens;
  @Autowired private PasswordEncoder passwordEncoder;
  @MockitoBean private JavaMailSender mail;

  @Test
  void changesPasswordAndKeepsThisSession() {
    String email = activeAccount();
    try (ApiClient me = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> changed =
          me.post("/api/v1/auth/password", change(PASSWORD, NEW_PASSWORD));

      assertThat(changed.statusCode()).isEqualTo(204);
      assertThat(me.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
    try (ApiClient again = new ApiClient(port).login(email, NEW_PASSWORD)) {
      assertThat(again.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
  }

  @Test
  void changePasswordEndsOtherSessions() {
    String email = activeAccount();
    try (ApiClient laptop = new ApiClient(port).login(email, PASSWORD);
        ApiClient phone = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> changed =
          laptop.post("/api/v1/auth/password", change(PASSWORD, NEW_PASSWORD));

      assertThat(changed.statusCode()).as(changed.body()).isEqualTo(204);
      assertThat(phone.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
      assertThat(laptop.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
  }

  @Test
  void wrongCurrentPasswordChangesNothing() {
    String email = activeAccount();
    try (ApiClient me = new ApiClient(port).login(email, PASSWORD);
        ApiClient other = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> refused =
          me.post("/api/v1/auth/password", change("not-the-current-1", NEW_PASSWORD));

      assertThat(refused.statusCode()).isEqualTo(400);
      assertThat(refused.body()).contains("\"code\":\"IDENTITY_WRONG_PASSWORD\"");
      assertThat(other.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
    try (ApiClient again = new ApiClient(port).login(email, PASSWORD)) {
      assertThat(again.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
  }

  @Test
  void commonOrSamePasswordIsRefusedWithReason() {
    String email = activeAccount();
    try (ApiClient me = new ApiClient(port).login(email, PASSWORD)) {
      HttpResponse<String> common =
          me.post("/api/v1/auth/password", change(PASSWORD, "12345678910"));
      HttpResponse<String> same = me.post("/api/v1/auth/password", change(PASSWORD, PASSWORD));
      HttpResponse<String> tooShort = me.post("/api/v1/auth/password", change(PASSWORD, "short"));

      assertThat(common.statusCode()).isEqualTo(400);
      assertThat(common.body())
          .contains("\"code\":\"IDENTITY_WEAK_PASSWORD\"")
          .contains("\"reason\":\"COMMON\"");
      assertThat(same.body()).contains("\"reason\":\"SAME_AS_CURRENT\"");
      assertThat(tooShort.statusCode()).isEqualTo(400);
    }
  }

  @Test
  void activationRejectsCommonPassword() throws Exception {
    Account invited = accounts.save(Account.invited(nextEmail()));
    String raw = "invite-token-" + SEQ.incrementAndGet();
    tokens.save(
        new OneTimeToken(
            invited.getId(),
            OneTimeToken.INVITE,
            sha256(raw),
            Instant.now().plus(1, ChronoUnit.HOURS)));

    try (ApiClient owner = new ApiClient(port)) {
      owner.get("/api/v1/auth/csrf");
      HttpResponse<String> refused =
          owner.post(
              "/api/v1/auth/activate",
              "{\"token\":\"%s\",\"password\":\"12345678910\"}".formatted(raw));

      assertThat(refused.statusCode()).isEqualTo(400);
      assertThat(refused.body())
          .contains("\"code\":\"IDENTITY_WEAK_PASSWORD\"")
          .contains("\"reason\":\"COMMON\"");
    }
    assertThat(accounts.findById(invited.getId()))
        .hasValueSatisfying(a -> assertThat(a.getStatus()).isEqualTo(AccountStatus.PENDING));
  }

  @Test
  void changePasswordSendsAlertEmail() {
    String email = activeAccount();
    try (ApiClient me = new ApiClient(port).login(email, PASSWORD)) {
      assertThat(
              me.post("/api/v1/auth/password", change("wrong-password-1", NEW_PASSWORD))
                  .statusCode())
          .isEqualTo(400);
      await()
          .during(Duration.ofMillis(200))
          .atMost(Duration.ofSeconds(2))
          .untilAsserted(() -> verify(mail, never()).send(any(SimpleMailMessage.class)));
      assertThat(me.post("/api/v1/auth/password", change(PASSWORD, NEW_PASSWORD)).statusCode())
          .isEqualTo(204);
    }
    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    SimpleMailMessage msg =
        await()
            .atMost(Duration.ofSeconds(10))
            .ignoreExceptions()
            .until(
                () -> {
                  verify(mail, atLeastOnce()).send(sent.capture());
                  return sent.getAllValues().stream()
                      .filter(m -> m.getTo() != null && List.of(m.getTo()).contains(email))
                      .findFirst()
                      .orElse(null);
                },
                m -> m != null);
    assertThat(msg.getSubject()).contains("Mật khẩu");
    assertThat(msg.getText())
        .contains(email, "giờ Việt Nam", "/me/sessions")
        .containsPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}");
  }

  @Test
  void mailFailureDoesNotBlockPasswordChange(CapturedOutput output) {
    doThrow(new MailSendException("SMTP down")).when(mail).send(any(SimpleMailMessage.class));
    String email = activeAccount();
    try (ApiClient me = new ApiClient(port).login(email, PASSWORD)) {
      assertThat(me.post("/api/v1/auth/password", change(PASSWORD, NEW_PASSWORD)).statusCode())
          .isEqualTo(204);
    }
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> assertThat(output.getOut()).contains("password change alert not sent"));
    try (ApiClient again = new ApiClient(port).login(email, NEW_PASSWORD)) {
      assertThat(again.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
  }

  private String activeAccount() {
    String email = nextEmail();
    accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    return email;
  }

  private static String nextEmail() {
    return "pwchange" + SEQ.incrementAndGet() + "@example.com";
  }

  private static String change(String current, String next) {
    return "{\"currentPassword\":\"%s\",\"newPassword\":\"%s\"}".formatted(current, next);
  }

  private static String sha256(String raw) throws Exception {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)));
  }
}
