package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-13 & US-14 (TASK-028): querying requests, filtering, paging and tenant isolation. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class RequestQueryIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private WorkflowFixture fx;
  private RequestWorld world;

  @BeforeEach
  void world() {
    fx =
        new WorkflowFixture(port, json, accounts, passwordEncoder, organization.groupId(), owner());
    world = new RequestWorld(fx, owner(), organization.groupId());
  }

  @AfterEach
  void logout() {
    fx.close();
  }

  @Test
  void readAccessIsScoped() {
    JsonNode created = world.submitted(world.annualId, "1");
    String id = created.get("id").asString();
    WorkflowFixture.Person colleague =
        fx.newPerson(
            world.company, world.unit, "Phạm Đồng Nghiệp", "Nhân viên", world.manager.id());
    ApiClient colleagueClient = fx.login(colleague.email());
    ApiClient otherHr = fx.userWithRole(fx.newCompany(), "HR");

    assertThat(world.staffClient.get("/api/v1/requests/" + id).statusCode()).isEqualTo(200);
    assertThat(world.managerClient.get("/api/v1/requests/" + id).statusCode()).isEqualTo(200);
    assertThat(world.hr.get("/api/v1/requests/" + id).statusCode()).isEqualTo(200);
    assertThat(colleagueClient.get("/api/v1/requests/" + id).statusCode()).isEqualTo(403);
    assertThat(otherHr.get("/api/v1/requests/" + id).statusCode()).isEqualTo(404);
  }

  @Test
  void listsMineWithPaging() {
    for (int i = 0; i < 3; i++) {
      JsonNode r = world.submitted(world.unpaidId, "1");
      if (i == 0) {
        world.staffClient.post("/api/v1/requests/" + r.get("id").asString() + "/cancel", "{}");
      }
    }

    HttpResponse<String> all =
        world.staffClient.get(
            "/api/v1/companies/" + world.company + "/requests/mine?page=0&size=2");
    assertThat(all.statusCode()).isEqualTo(200);
    JsonNode page = fx.read(all);
    assertThat(page.get("content")).hasSize(2);
    assertThat(page.get("totalElements").asInt()).isEqualTo(3);
    assertThat(page.get("totalPages").asInt()).isEqualTo(2);

    HttpResponse<String> cancelled =
        world.staffClient.get(
            "/api/v1/companies/" + world.company + "/requests/mine?status=CANCELLED");
    assertThat(fx.read(cancelled).get("content")).hasSize(1);
  }

  @Test
  void pendingApprovalsAreMine() {
    world.setBalance(world.staff.id(), 2026, "12", "5");
    JsonNode leave = world.submitted(world.annualId, "2");
    String id = leave.get("id").asString();

    HttpResponse<String> managerBox =
        world.managerClient.get(
            "/api/v1/companies/" + world.company + "/requests/pending-approval");
    assertThat(managerBox.statusCode()).isEqualTo(200);
    JsonNode rows = fx.read(managerBox).get("content");
    assertThat(rows).hasSize(1);
    assertThat(rows.get(0).get("id").asString()).isEqualTo(id);
    assertThat(rows.get(0).get("submitterRemainingLeave").asDouble()).isEqualTo(7.0);

    // staff lacks REQUESTS:APPROVE
    assertThat(
            world
                .staffClient
                .get("/api/v1/companies/" + world.company + "/requests/pending-approval")
                .statusCode())
        .isEqualTo(403);
  }

  @Test
  void companyIsolation() {
    JsonNode created = world.submitted(world.annualId, "1");
    String id = created.get("id").asString();
    String other = fx.newCompany();
    ApiClient otherHr = fx.userWithRole(other, "HR");

    assertThat(otherHr.get("/api/v1/requests/" + id).statusCode()).isEqualTo(404);
    assertThat(
            otherHr
                .get("/api/v1/companies/" + world.company + "/requests/pending-approval")
                .statusCode())
        .isEqualTo(404);
    List<String> ids = new ArrayList<>();
    fx.read(otherHr.get("/api/v1/companies/" + other + "/requests/pending-approval"))
        .get("content")
        .forEach(r -> ids.add(r.get("id").asString()));
    assertThat(ids).isEmpty();
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
