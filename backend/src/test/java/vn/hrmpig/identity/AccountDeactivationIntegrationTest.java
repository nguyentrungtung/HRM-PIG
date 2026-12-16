package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.LeavingScheduler;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.identity.internal.service.AccountDeactivationScheduler;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** BR-41 (TASK-023): the login account of an employee who left is locked after the last day. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AccountDeactivationIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "hr-fixture-password"; // HrFixture's, kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private AccountDeactivationScheduler deactivation;
  @Autowired private LeavingScheduler leaving;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private ApiClient hr;
  private String company;
  private String unit;
  private String staffRoleId;
  private String employee;
  private String email;
  private UUID accountId;
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

  @BeforeEach
  void employeeWithAccount() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("D" + HrFixture.suffix().substring(0, 5));
    unit = fx.newUnit(company, "U" + HrFixture.suffix(), "Phòng");
    staffRoleId = roleId("Nhân viên");
    email = HrFixture.email();
    fx.accountWithEmail(email);
    employee = createEmployee(email);
    accountId = accounts.findByEmailIgnoreCase(email).orElseThrow().getId();
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void locksAfterLastDay() {
    ApiClient x = fx.login(email);
    assertThat(leave(today).statusCode()).isEqualTo(204);

    deactivation.applyDue(today); // last day not over yet
    assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(200);

    deactivation.applyDue(today.plusDays(1));
    deactivation.applyDue(today.plusDays(1)); // a second run changes nothing
    leaving.applyDue(today.plusDays(1));

    Account account = accounts.findById(accountId).orElseThrow();
    assertThat(account.getStatus()).isEqualTo(AccountStatus.DISABLED);
    assertThat(account.getDisabledReason()).isEqualTo(Account.LEFT);
    assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    assertThat(fx.read(hr.get("/api/v1/employees/" + employee)).get("status").asString())
        .isEqualTo("TERMINATED");
  }

  @Test
  void blockedAfterMidnightBeforeJob() {
    ApiClient x = fx.login(email);

    assertThat(leave(today.minusDays(1)).statusCode()).isEqualTo(204);

    // the job has not run: the last day being over is enough
    assertThat(x.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    assertThat(login(PASSWORD).body()).contains("IDENTITY_ACCOUNT_DEACTIVATED");

    // the scheduled entry point (not only applyDue through the proxy) stores the lock
    deactivation.scheduledRun();
    Account account = accounts.findById(accountId).orElseThrow();
    assertThat(account.getStatus()).isEqualTo(AccountStatus.DISABLED);
    assertThat(account.getDisabledReason()).isEqualTo(Account.LEFT);
  }

  @Test
  void leftAccountCannotLogIn() {
    leave(today.minusDays(1));
    deactivation.applyDue(today);

    HttpResponse<String> right = login(PASSWORD);
    HttpResponse<String> wrong = login("not-the-password-1");

    assertThat(right.statusCode()).isEqualTo(403);
    assertThat(right.body()).contains("IDENTITY_ACCOUNT_DEACTIVATED");
    assertThat(wrong.statusCode()).isEqualTo(401);
    assertThat(wrong.body()).contains("IDENTITY_BAD_CREDENTIALS");
  }

  @Test
  void cancelledLeavingDoesNotLock() {
    leave(today);
    assertThat(hr.delete("/api/v1/employees/" + employee + "/leaving").statusCode()).isEqualTo(204);

    deactivation.applyDue(today.plusDays(1));

    Account account = accounts.findById(accountId).orElseThrow();
    assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(account.getDeactivateAfter()).isNull();
    assertThat(login(PASSWORD).statusCode()).isEqualTo(204);
  }

  @Test
  void unlockClearsLeaving() {
    leave(today.minusDays(1));
    deactivation.applyDue(today);

    HttpResponse<String> unlocked =
        fx.admin().post("/api/v1/accounts/" + accountId + "/unlock", null);

    assertThat(unlocked.statusCode()).as(unlocked.body()).isEqualTo(204);
    Account account = accounts.findById(accountId).orElseThrow();
    assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
    assertThat(account.getDeactivateAfter()).isNull();
    assertThat(account.getDisabledReason()).isNull();
    assertThat(login(PASSWORD).statusCode()).isEqualTo(204);
  }

  @Test
  void creatingAccountForLeavingEmployeeSchedulesDeactivation() {
    String leavingEmail = HrFixture.email();
    String leavingEmp = createEmployee(leavingEmail);
    LocalDate lastDay = today.plusDays(1);
    hr.put(
        "/api/v1/employees/" + leavingEmp + "/leaving",
        fx.write(Map.of("lastDay", lastDay.toString(), "reason", "Nghỉ dự kiến")));

    HttpResponse<String> created = createAccount(leavingEmail);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    UUID createdId = UUID.fromString(fx.read(created).get("id").asString());
    assertThat(fx.read(created).get("deactivateAfter").asString()).isEqualTo(lastDay.toString());
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(hr.get("/api/v1/employees/" + leavingEmp)).get("accountId").asString())
                .isEqualTo(createdId.toString()));

    Account saved = accounts.findById(createdId).orElseThrow();
    saved.activate(passwordEncoder.encode(PASSWORD));
    accounts.save(saved);
    deactivation.applyDue(lastDay);
    assertThat(accounts.findById(createdId).orElseThrow().getStatus())
        .isEqualTo(AccountStatus.ACTIVE);

    deactivation.applyDue(lastDay.plusDays(1));
    Account locked = accounts.findById(createdId).orElseThrow();
    assertThat(locked.getStatus()).isEqualTo(AccountStatus.DISABLED);
    assertThat(locked.getDisabledReason()).isEqualTo(Account.LEFT);
  }

  @Test
  void rejectsAccountForTerminatedOrPastLeavingEmployee() {
    String terminatedEmail = HrFixture.email();
    String terminatedEmp = createEmployee(terminatedEmail);
    hr.put(
        "/api/v1/employees/" + terminatedEmp + "/leaving",
        fx.write(Map.of("lastDay", today.minusDays(1).toString(), "reason", "Đã nghỉ")));
    leaving.applyDue(today);

    HttpResponse<String> forTerminated = createAccount(terminatedEmail);
    assertThat(forTerminated.statusCode()).isEqualTo(422);
    assertThat(forTerminated.body()).contains("IDENTITY_EMPLOYEE_LEFT");
    assertThat(accounts.findByEmailIgnoreCase(terminatedEmail)).isEmpty();
    verify(mail, never())
        .send(
            argThat((SimpleMailMessage m) ->
                m.getTo() != null && List.of(m.getTo()).contains(terminatedEmail)));

    String pastEmail = HrFixture.email();
    String pastEmp = createEmployee(pastEmail);
    hr.put(
        "/api/v1/employees/" + pastEmp + "/leaving",
        fx.write(Map.of("lastDay", today.minusDays(1).toString(), "reason", "Quá hạn")));
    HttpResponse<String> forPast = createAccount(pastEmail);
    assertThat(forPast.statusCode()).isEqualTo(422);
    assertThat(forPast.body()).contains("IDENTITY_EMPLOYEE_LEFT");

    String activeEmail = HrFixture.email();
    fx.accountWithEmail(activeEmail);
    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + terminatedEmp));
    Map<String, Object> relink =
        HrFixture.profile(company, unit, detail.get("nationalId").asString(), activeEmail);
    relink.put("version", detail.get("version").asLong());
    HttpResponse<String> updateResp =
        fx.admin().put("/api/v1/employees/" + terminatedEmp, fx.write(relink));
    assertThat(updateResp.statusCode()).isEqualTo(409);
    assertThat(updateResp.body()).contains("EMPLOYEE_LEAVING_NOT_CANCELLABLE");
  }

  private String createEmployee(String empEmail) {
    HttpResponse<String> created =
        fx.admin()
            .post(
                "/api/v1/employees",
                fx.write(HrFixture.profile(company, unit, HrFixture.nationalId(), empEmail)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private HttpResponse<String> createAccount(String accountEmail) {
    return fx.admin()
        .post(
            "/api/v1/companies/" + company + "/accounts",
            "{\"email\":\"%s\",\"roleId\":\"%s\"}".formatted(accountEmail, staffRoleId));
  }

  private String roleId(String name) {
    for (JsonNode role : fx.read(fx.admin().get("/api/v1/companies/" + company + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("no role " + name);
  }

  private HttpResponse<String> leave(LocalDate lastDay) {
    return hr.put(
        "/api/v1/employees/" + employee + "/leaving",
        fx.write(Map.of("lastDay", lastDay.toString(), "reason", "Nghỉ theo nguyện vọng")));
  }

  private HttpResponse<String> login(String password) {
    try (ApiClient browser = new ApiClient(port)) {
      browser.get("/api/v1/auth/csrf");
      return browser.post(
          "/api/v1/auth/login",
          "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password));
    }
  }
}
