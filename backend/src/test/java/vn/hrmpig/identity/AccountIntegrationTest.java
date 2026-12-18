package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.atLeastOnce;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.NullNode;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.OutboxTestSupport;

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
  private static final Pattern TOKEN = Pattern.compile("/activate\\?token=([A-Za-z0-9_-]+)");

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
    HttpResponse<String> created = invite(email);

    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode body = json.readTree(created.body());
    assertThat(body.get("status").asString()).isEqualTo("PENDING");
    assertThat(body.get("role").get("roleName").asString()).isEqualTo("Nhân viên");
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
    invite(email);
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
    final OutboxTestSupport.MailSwitch mailSwitch =
        OutboxTestSupport.stubFailUntilRecovered(mail, "SMTP down");
    String email = "retry-" + UUID.randomUUID() + "@congty.vn";

    HttpResponse<String> created = invite(email);
    assertThat(created.statusCode()).isEqualTo(201);
    String id = json.readTree(created.body()).get("id").asString();
    OutboxTestSupport.awaitFailedPublication(owner(), id);

    mailSwitch.recover();
    failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(mailSwitch.delivered())
                .anySatisfy(m -> {
                  assertThat(m.getTo()).contains(email);
                  assertThat(m.getText()).contains("/activate?token=");
                }));
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(openInvitations(id)).isZero());
  }

  @Test
  void lockedAccountIsLoggedOutOnNextRequest() {
    String email = activeAccount(false);
    String id = accounts.findByEmailIgnoreCase(email).orElseThrow().getId().toString();
    String company = newCompany();
    assertThat(setRole(id, company, roleId(company, "Nhân viên")).statusCode()).isEqualTo(200);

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
    String company = newCompany();
    String role = roleId(company, "Nhân viên");
    admin.post(accountsPath(company), account(email, role));

    HttpResponse<String> duplicate =
        admin.post(accountsPath(company), account(email.toUpperCase(), role));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("IDENTITY_EMAIL_EXISTS");
  }

  @Test
  void unitScopedRoleNeedsUnitOfItsCompany() {
    String company = newCompany();
    String manager = roleId(company, "Quản lý");

    HttpResponse<String> refused =
        admin.post(
            accountsPath(company), account("m-" + UUID.randomUUID() + "@congty.vn", manager));

    assertThat(refused.statusCode()).isEqualTo(422);
    assertThat(refused.body()).contains("IDENTITY_INVALID_ASSIGNMENT");
  }

  @Test
  void refusesRoleOfAnotherCompany() {
    String id = accountIdOf(activeAccount(false));
    String company = newCompany();
    String other = newCompany();
    String hr = roleId(company, "HR");
    setRole(id, company, hr);

    HttpResponse<String> refused = setRole(id, company, roleId(other, "HR"));
    HttpResponse<String> legacyTwoRolesSameCompany =
        admin.put(
            "/api/v1/accounts/" + id + "/assignments",
            "{\"assignments\":[{\"roleId\":\"%s\"},{\"roleId\":\"%s\"}]}"
                .formatted(hr, roleId(company, "Nhân viên")));

    assertThat(refused.statusCode()).isEqualTo(422);
    assertThat(refused.body()).contains("IDENTITY_INVALID_ASSIGNMENT");
    assertThat(legacyTwoRolesSameCompany.statusCode()).isEqualTo(422);
    assertThat(legacyTwoRolesSameCompany.body()).contains("IDENTITY_INVALID_ASSIGNMENT");
    assertThat(roleIn(company, id).get("roleId").asString()).isEqualTo(hr);
  }

  @Test
  void databaseKeepsOneRolePerCompany() {
    String id = accountIdOf(activeAccount(false));
    String company = newCompany();
    setRole(id, company, roleId(company, "HR"));

    assertThatThrownBy(() ->
            owner()
                .update(
                    "insert into iam_role_assignment (id, group_id, company_id, account_id,"
                        + " role_id, created_at, updated_at, version) select ?::uuid,"
                        + " group_id, company_id, account_id, ?::uuid, now(), now(), 0 from"
                        + " iam_role_assignment where account_id = ?::uuid",
                    UUID.randomUUID().toString(),
                    roleId(company, "Nhân viên"),
                    id))
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("uq_iam_role_assignment_company");
  }

  @Test
  void replacesRoleInOneCompanyOnly() {
    String id = accountIdOf(activeAccount(false));
    String first = newCompany();
    String second = newCompany();
    setRole(id, first, roleId(first, "HR"));
    setRole(id, second, roleId(second, "HR"));

    HttpResponse<String> changed = setRole(id, first, roleId(first, "Nhân viên"));

    assertThat(changed.statusCode()).isEqualTo(200);
    assertThat(json.readTree(changed.body()).get("role").get("roleName").asString())
        .isEqualTo("Nhân viên");
    assertThat(roleIn(first, id).get("roleName").asString()).isEqualTo("Nhân viên");
    assertThat(roleIn(second, id).get("roleName").asString()).isEqualTo("HR");
  }

  @Test
  void removesAccountFromCompany() {
    String email = activeAccount(false);
    String id = accountIdOf(email);
    String company = newCompany();
    String other = newCompany();
    setRole(id, company, roleId(company, "Nhân viên"));
    setRole(id, other, roleId(other, "Nhân viên"));
    String manager = activeAccount(false);
    setRole(accountIdOf(manager), company, roleId(company, "Quản trị"));

    assertThat(admin.delete(rolePath(id, company)).statusCode()).isEqualTo(204);

    assertThat(roleIn(company, id).isNull()).isTrue();
    assertThat(roleIn(other, id).get("roleName").asString()).isEqualTo("Nhân viên");
    try (ApiClient client = new ApiClient(port).login(manager, PASSWORD)) {
      HttpResponse<String> listed = client.get(accountsPath(company));
      assertThat(listed.statusCode()).isEqualTo(200);
      assertThat(listed.body()).doesNotContain(email);
    }
  }

  @Test
  void refusesRemovalWithoutRight() {
    String id = accountIdOf(activeAccount(false));
    String company = newCompany();
    setRole(id, company, roleId(company, "HR"));
    String employee = activeAccount(false);
    setRole(accountIdOf(employee), company, roleId(company, "Nhân viên"));

    try (ApiClient client = new ApiClient(port).login(employee, PASSWORD)) {
      assertThat(client.delete(rolePath(id, company)).statusCode()).isEqualTo(403);
    }
    assertThat(roleIn(company, id).get("roleName").asString()).isEqualTo("HR");
  }

  @Test
  void listsAccountsOfTheCompanyWithTheirRoleThere() {
    String email = activeAccount(false);
    String id = accountIdOf(email);
    String company = newCompany();
    String other = newCompany();
    setRole(id, company, roleId(company, "HR"));

    assertThat(
            admin
                .post(
                    accountsPath(company),
                    account("c-" + UUID.randomUUID() + "@x.vn", roleId(other, "HR")))
                .statusCode())
        .isEqualTo(422);
    assertThat(roleIn(company, id).get("roleName").asString()).isEqualTo("HR");
    assertThat(roleIn(other, id).isNull()).isTrue();
    assertThat(admin.get("/api/v1/accounts").statusCode()).isEqualTo(200);
  }

  private static String accountsPath(String company) {
    return "/api/v1/companies/" + company + "/accounts";
  }

  private HttpResponse<String> invite(String email) {
    String company = newCompany();
    return admin.post(accountsPath(company), account(email, roleId(company, "Nhân viên")));
  }

  private HttpResponse<String> setRole(String accountId, String company, String roleId) {
    return admin.put(rolePath(accountId, company), "{\"roleId\":\"%s\"}".formatted(roleId));
  }

  private static String rolePath(String accountId, String company) {
    return "/api/v1/accounts/" + accountId + "/companies/" + company + "/role";
  }

  /** The account's role in the company, as the system administrator lists it (null node: none). */
  private JsonNode roleIn(String company, String accountId) {
    HttpResponse<String> listed = admin.get(accountsPath(company));
    assertThat(listed.statusCode()).isEqualTo(200);
    for (JsonNode account : json.readTree(listed.body())) {
      if (account.get("id").asString().equals(accountId)) {
        return account.hasNonNull("role") ? account.get("role") : NullNode.getInstance();
      }
    }
    throw new AssertionError("account not listed " + accountId);
  }

  private String accountIdOf(String email) {
    return accounts.findByEmailIgnoreCase(email).orElseThrow().getId().toString();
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
    return "{\"email\":\"%s\",\"roleId\":\"%s\"}".formatted(email, roleId);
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
