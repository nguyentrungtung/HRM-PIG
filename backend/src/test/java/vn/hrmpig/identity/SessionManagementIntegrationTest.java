package vn.hrmpig.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** BR-40 (TASK-023 AC4, AC5, AC12, AC13): list, end one, revoke all sessions of an account. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class SessionManagementIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private FindByIndexNameSessionRepository<? extends Session> sessions;

  private HrFixture fx;
  private String company;

  @BeforeEach
  void companyWithAdmin() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("S" + HrFixture.suffix().substring(0, 5));
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void listsSessionsWithoutRealIds() {
    String email = fx.accountWithRole(company, "Nhân viên");
    ApiClient first = fx.login(email);
    fx.login(email);

    HttpResponse<String> listed = first.get("/api/v1/auth/sessions");

    assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
    JsonNode items = fx.read(listed);
    assertThat(items.size()).isEqualTo(2);
    assertThat(items.valueStream().filter(s -> s.get("current").asBoolean()).count()).isEqualTo(1);
    for (JsonNode item : items) {
      assertThat(item.get("handle").asString()).hasSize(32);
      assertThat(item.hasNonNull("browser")).isTrue();
      assertThat(item.hasNonNull("os")).isTrue();
      assertThat(item.hasNonNull("ip")).isTrue();
      assertThat(item.hasNonNull("createdAt")).isTrue();
      assertThat(item.hasNonNull("lastAccessedAt")).isTrue();
    }
    Set<String> realIds = sessions.findByPrincipalName(accountId(first)).keySet();
    assertThat(realIds).hasSize(2).allSatisfy(id -> assertThat(listed.body()).doesNotContain(id));
  }

  @Test
  void logsOutOneSession() {
    String email = fx.accountWithRole(company, "Nhân viên");
    ApiClient a = fx.login(email);
    ApiClient b = fx.login(email);
    ApiClient c = fx.login(email);
    String handleOfB = handleOf(b);

    HttpResponse<String> ended = a.delete("/api/v1/auth/sessions/" + handleOfB);

    assertThat(ended.statusCode()).as(ended.body()).isEqualTo(204);
    assertThat(b.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    assertThat(a.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    assertThat(c.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
    assertThat(a.delete("/api/v1/auth/sessions/" + "0".repeat(32)).statusCode()).isEqualTo(404);
  }

  @Test
  void adminRevokesAllSessions() {
    String email = fx.accountWithRole(company, "Nhân viên");
    ApiClient one = fx.login(email);
    ApiClient two = fx.login(email);
    ApiClient admin = fx.userWithRole(company, "Quản trị");

    HttpResponse<String> revoked =
        admin.post("/api/v1/accounts/" + accountId(one) + "/sessions/revoke", "{}");

    assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(204);
    assertThat(one.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    assertThat(two.get("/api/v1/auth/me").statusCode()).isEqualTo(401);
    assertThat(fx.login(email).get("/api/v1/auth/me").statusCode()).isEqualTo(200);
  }

  @Test
  void revokeNeedsUsersUpdateInCompany() {
    String email = fx.accountWithRole(company, "Nhân viên");
    ApiClient target = fx.login(email);
    ApiClient colleague = fx.userWithRole(company, "Nhân viên");
    String other = fx.newCompany("T" + HrFixture.suffix().substring(0, 5));
    ApiClient foreignAdmin = fx.userWithRole(other, "Quản trị");

    HttpResponse<String> byColleague =
        colleague.post("/api/v1/accounts/" + accountId(target) + "/sessions/revoke", "{}");
    HttpResponse<String> byForeignAdmin =
        foreignAdmin.post("/api/v1/accounts/" + accountId(target) + "/sessions/revoke", "{}");

    assertThat(byColleague.statusCode()).as(byColleague.body()).isEqualTo(403);
    assertThat(byForeignAdmin.statusCode()).as(byForeignAdmin.body()).isIn(403, 404);
    assertThat(target.get("/api/v1/auth/me").statusCode()).isEqualTo(200);
  }

  private String accountId(ApiClient client) {
    return fx.read(client.get("/api/v1/auth/me")).get("id").asString();
  }

  private String handleOf(ApiClient client) {
    for (JsonNode item : fx.read(client.get("/api/v1/auth/sessions"))) {
      if (item.get("current").asBoolean()) {
        return item.get("handle").asString();
      }
    }
    throw new AssertionError("no current session");
  }
}
