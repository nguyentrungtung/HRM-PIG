package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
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
  private String employee;
  private String email;
  private UUID accountId;
  private final LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));

  @BeforeEach
  void employeeWithAccount() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    String company = fx.newCompany("D" + HrFixture.suffix().substring(0, 5));
    String unit = fx.newUnit(company, "U" + HrFixture.suffix(), "Phòng");
    email = HrFixture.email();
    fx.accountWithEmail(email);
    HttpResponse<String> created =
        fx.admin()
            .post(
                "/api/v1/employees",
                fx.write(HrFixture.profile(company, unit, HrFixture.nationalId(), email)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    employee = fx.read(created).get("id").asString();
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
