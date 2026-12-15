package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.entity.KnownDevice;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.repository.KnownDeviceRepository;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** BR-40 (TASK-023): e-mail alert when an account signs in from a browser it never used. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class LoginAlertIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong();
  private static final String PASSWORD =
      "login-alert-test-1"; // test-only fixture, kit:allow-secret
  private static final String CHROME_ON_WINDOWS =
      "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko)"
          + " Chrome/131.0.0.0 Safari/537.36";
  private static final String FIREFOX_ON_LINUX =
      "Mozilla/5.0 (X11; Linux x86_64; rv:133.0) Gecko/20100101 Firefox/133.0";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private KnownDeviceRepository devices;
  @Autowired private PasswordEncoder passwordEncoder;
  @MockitoBean private JavaMailSender mail;

  @Test
  void firstLoginAndKnownDeviceSendNothing() {
    String email = activeAccount();
    UUID id = accounts.findByEmailIgnoreCase(email).orElseThrow().getId();

    try (ApiClient browser = new ApiClient(port, CHROME_ON_WINDOWS).login(email, PASSWORD)) {
      String cookie = browser.cookie("HRM_DEVICE");
      assertThat(cookie).isNotBlank();
      List<KnownDevice> known = devices.findByAccountId(id);
      assertThat(known).hasSize(1);
      // only the hash is stored
      assertThat(known.getFirst().getTokenHash()).hasSize(64).isNotEqualTo(cookie);

      browser.post("/api/v1/auth/logout", null);
      browser.login(email, PASSWORD);

      assertThat(browser.cookie("HRM_DEVICE")).isEqualTo(cookie);
      assertThat(devices.findByAccountId(id)).hasSize(1);
    }
    assertNoMailTo(email);
  }

  @Test
  void newDeviceSendsAlert() {
    String email = activeAccount();
    try (ApiClient laptop = new ApiClient(port, FIREFOX_ON_LINUX).login(email, PASSWORD);
        ApiClient stranger = new ApiClient(port, CHROME_ON_WINDOWS).login(email, PASSWORD)) {
      assertThat(stranger.cookie("HRM_DEVICE"))
          .isNotBlank()
          .isNotEqualTo(laptop.cookie("HRM_DEVICE"));
    }

    SimpleMailMessage alert = mailTo(email);
    assertThat(alert.getSubject()).contains("Đăng nhập");
    assertThat(alert.getText())
        .contains("Chrome")
        .contains("Windows")
        .contains("127.0.0.1")
        .containsPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}")
        .contains("giờ Việt Nam");
    UUID id = accounts.findByEmailIgnoreCase(email).orElseThrow().getId();
    assertThat(devices.findByAccountId(id)).hasSize(2);
  }

  @Test
  void mailFailureDoesNotBlockLogin() {
    doThrow(new MailSendException("SMTP down")).when(mail).send(any(SimpleMailMessage.class));
    String email = activeAccount();
    try (ApiClient laptop = new ApiClient(port).login(email, PASSWORD);
        ApiClient stranger = new ApiClient(port, CHROME_ON_WINDOWS).login(email, PASSWORD)) {
      assertThat(stranger.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
      await()
          .atMost(Duration.ofSeconds(10))
          .untilAsserted(() -> verify(mail, atLeastOnce()).send(any(SimpleMailMessage.class)));
      assertThat(stranger.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    }
  }

  private SimpleMailMessage mailTo(String email) {
    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    return await()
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
  }

  private void assertNoMailTo(String email) {
    await()
        .during(Duration.ofSeconds(1))
        .atMost(Duration.ofSeconds(3))
        .untilAsserted(() ->
            verify(mail, never())
                .send(
                    argThat((SimpleMailMessage m) ->
                        m.getTo() != null && List.of(m.getTo()).contains(email))));
  }

  private String activeAccount() {
    String email = "alert" + SEQ.incrementAndGet() + "-" + UUID.randomUUID() + "@example.com";
    accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    return email;
  }
}
