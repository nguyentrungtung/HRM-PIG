package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-09 (TASK-015): accounts, activation e-mail through the outbox, locking. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AccountIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD =
      "account-test-password"; // test-only fixture, kit:allow-secret
  private static final String NEW_PASSWORD =
      "chosen-by-owner-1"; // test-only fixture, kit:allow-secret
  private static final Pattern TOKEN = Pattern.compile("kich-hoat\\?token=([A-Za-z0-9_-]+)");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private FailedEventPublications failed;
  @MockitoBean private JavaMailSender mail;

  private ApiClient admin;

  @BeforeEach
  void loginAsSystemAdmin() {
    admin = new ApiClient(port).login(activeAccount(true), PASSWORD);
  }

  @AfterEach
  void logout() {
    admin.close();
  }

  @Test
  void invitedAccountActivatesOnceAndLogsIn() {
    String email = "x-" + UUID.randomUUID() + "@congty.vn";
    HttpResponse<String> created = admin.post("/api/v1/accounts", account(email, employeeRole()));

    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode body = json.readTree(created.body());
    assertThat(body.get("status").asString()).isEqualTo("PENDING");
    assertThat(body.get("assignments").get(0).get("roleName").asString()).isEqualTo("Nhân viên");
    String token = tokenSentTo(email);

    try (ApiClient owner = new ApiClient(port)) {
      owner.get("/api/v1/auth/csrf");
      assertThat(owner.post("/api/v1/auth/activate", activation(token, NEW_PASSWORD)).statusCode())
          .isEqualTo(204);
      HttpResponse<String> again =
          owner.post("/api/v1/auth/activate", activation(token, NEW_PASSWORD));
      assertThat(again.statusCode()).isEqualTo(400);
      assertThat(again.body()).contains("IDENTITY_TOKEN_INVALID");
    }
    try (ApiClient owner = new ApiClient(port).login(email, NEW_PASSWORD)) {
      assertThat(owner.get("/api/v1/auth/me").body()).contains("REQUESTS:CREATE");
    }
    // ADR-0013: only the hash is stored — the outbox never holds the raw token
    assertThat(
            owner()
                .queryForObject(
                    "select count(*) from event_publication where serialized_event like ?",
                    Integer.class,
                    "%" + token + "%"))
        .isZero();
  }

  @Test
  void expiredOrShortActivationIsRejected() throws Exception {
    String email = "late-" + UUID.randomUUID() + "@congty.vn";
    admin.post("/api/v1/accounts", account(email, employeeRole()));
    String token = tokenSentTo(email);
    owner()
        .update(
            "update iam_one_time_token set expires_at = now() - interval '1 minute'"
                + " where token_hash = ?",
            sha256(token));

    try (ApiClient owner = new ApiClient(port)) {
      owner.get("/api/v1/auth/csrf");
      HttpResponse<String> expired =
          owner.post("/api/v1/auth/activate", activation(token, NEW_PASSWORD));
      HttpResponse<String> shortPassword =
          owner.post("/api/v1/auth/activate", activation(token, "123456789"));

      assertThat(expired.statusCode()).isEqualTo(400);
      assertThat(expired.body()).contains("IDENTITY_TOKEN_INVALID");
      assertThat(shortPassword.statusCode()).isEqualTo(400);
      assertThat(shortPassword.body()).contains("COMMON_VALIDATION_FAILED");
    }
  }

  @Test
  void failedEmailStaysInTheOutboxAndIsSentAgain() {
    doThrow(new MailSendException("SMTP down"))
        .doNothing()
        .when(mail)
        .send(any(SimpleMailMessage.class));
    String email = "retry-" + UUID.randomUUID() + "@congty.vn";

    HttpResponse<String> created = admin.post("/api/v1/accounts", account(email, employeeRole()));
    assertThat(created.statusCode()).isEqualTo(201);
    String id = json.readTree(created.body()).get("id").asString();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(openInvitations(id)).isEqualTo(1));

    failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

    assertThat(tokenSentTo(email)).isNotBlank();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(openInvitations(id)).isZero());
    doNothing().when(mail).send(any(SimpleMailMessage.class));
  }

  @Test
  void lockedAccountIsLoggedOutOnNextRequest() {
    String email = activeAccount(false);
    String id = accounts.findByEmailIgnoreCase(email).orElseThrow().getId().toString();
    assertThat(
            admin
                .put(
                    "/api/v1/accounts/" + id + "/assignments",
                    "{\"assignments\":[{\"roleId\":\"%s\"}]}".formatted(employeeRole()))
                .statusCode())
        .isEqualTo(200);

    try (ApiClient x = new ApiClient(port).login(email, PASSWORD)) {
      assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(200);

      assertThat(admin.post("/api/v1/accounts/" + id + "/lock", "{}").statusCode()).isEqualTo(204);

      assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
      assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    }
    try (ApiClient again = new ApiClient(port)) {
      again.get("/api/v1/auth/csrf");
      String login = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD);
      assertThat(again.post("/api/v1/auth/login", login).statusCode()).isEqualTo(401);
    }
    assertThat(admin.post("/api/v1/accounts/" + id + "/unlock", "{}").statusCode()).isEqualTo(204);
    assertThat(accounts.findByEmailIgnoreCase(email).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.ACTIVE);
  }

  @Test
  void duplicateEmailIsRejected() {
    String email = "dup-" + UUID.randomUUID() + "@congty.vn";
    admin.post("/api/v1/accounts", account(email, employeeRole()));

    HttpResponse<String> duplicate =
        admin.post("/api/v1/accounts", account(email.toUpperCase(), employeeRole()));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("IDENTITY_EMAIL_EXISTS");
  }

  @Test
  void unitScopedRoleNeedsUnitOfItsCompany() {
    String company = newCompany();
    String manager = roleId(company, "Quản lý");

    HttpResponse<String> refused =
        admin.post("/api/v1/accounts", account("m-" + UUID.randomUUID() + "@congty.vn", manager));

    assertThat(refused.statusCode()).isEqualTo(422);
    assertThat(refused.body()).contains("IDENTITY_INVALID_ASSIGNMENT");
  }

  private String tokenSentTo(String email) {
    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    // the mail goes out asynchronously after commit: keep polling while verify() still fails
    return await()
        .atMost(Duration.ofSeconds(10))
        .ignoreExceptions()
        .until(
            () -> {
              verify(mail, atLeastOnce()).send(sent.capture());
              List<SimpleMailMessage> toEmail =
                  sent.getAllValues().stream()
                      .filter(m -> m.getTo() != null && List.of(m.getTo()).contains(email))
                      .toList();
              if (toEmail.isEmpty()) {
                return null;
              }
              Matcher link = TOKEN.matcher(toEmail.getLast().getText());
              return link.find() ? link.group(1) : null;
            },
            token -> token != null);
  }

  private int openInvitations(String accountId) {
    return owner()
        .queryForObject(
            "select count(*) from event_publication where completion_date is null"
                + " and serialized_event like ?",
            Integer.class,
            "%" + accountId + "%");
  }

  private String employeeRole() {
    return roleId(newCompany(), "Nhân viên");
  }

  private String roleId(String company, String name) {
    for (JsonNode role :
        json.readTree(admin.get("/api/v1/companies/" + company + "/roles").body())) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }

  private String newCompany() {
    String code = AccessIntegrationTest.suffix();
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private String activeAccount(boolean systemAdmin) {
    String email = "acc-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private static String account(String email, String roleId) {
    return "{\"email\":\"%s\",\"assignments\":[{\"roleId\":\"%s\"}]}".formatted(email, roleId);
  }

  private static String activation(String token, String password) {
    return "{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, password);
  }

  private static String sha256(String token) throws Exception {
    return HexFormat.of()
        .formatHex(
            MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
