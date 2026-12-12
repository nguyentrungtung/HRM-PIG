package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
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

/** US-13 AC4 & US-14 AC5–AC7 (TASK-028): approve, reject, cancel and concurrency. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@Import(RecordedEvents.class)
class RequestDecisionIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RecordedEvents events;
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

  // ------------------------------------------------------------------------------- AC4

  @Test
  void submitterCancelsOpenRequest() {
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();
    assertThat(pendingIds(world.managerClient)).contains(id);

    HttpResponse<String> cancelled =
        world.staffClient.post("/api/v1/requests/" + id + "/cancel", "{}");

    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);
    assertThat(fx.read(cancelled).get("status").asString()).isEqualTo("CANCELLED");
    assertThat(pendingIds(world.managerClient)).doesNotContain(id);
  }

  @Test
  void refusesInvalidCancel() {
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();
    // stranger cannot cancel
    assertThat(world.managerClient.post("/api/v1/requests/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(403);
    // once approved, cannot cancel
    assertThat(world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(world.staffClient.post("/api/v1/requests/" + id + "/cancel", "{}").statusCode())
        .isEqualTo(409);
  }

  // ------------------------------------------------------------------------------- AC5

  @Test
  void finalApprovalDeductsLeave() {
    world.setBalance(world.staff.id(), 2026, "12", "4");
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();

    HttpResponse<String> approved =
        world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}");

    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
    JsonNode body = fx.read(approved);
    assertThat(body.get("status").asString()).isEqualTo("APPROVED");
    assertThat(body.get("submitterRemainingLeave").asDouble()).isEqualTo(6.0);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(6.0);
    assertThat(events.of(RequestDecided.class))
        .anySatisfy(e -> {
          assertThat(e.requestId().toString()).isEqualTo(id);
          assertThat(e.outcome()).isEqualTo(RequestDecided.Outcome.APPROVED);
        });
  }

  @Test
  void approvesStepByStep() {
    world.setBalance(world.staff.id(), 2026, "12", "2");
    configureTwoSteps();
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();

    HttpResponse<String> step1 =
        world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(step1.statusCode()).as(step1.body()).isEqualTo(200);
    JsonNode mid = fx.read(step1);
    assertThat(mid.get("status").asString()).isEqualTo("IN_REVIEW");
    assertThat(mid.get("currentStep").asInt()).isEqualTo(2);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(2.0);
    assertThat(pendingIds(world.hr)).contains(id);

    HttpResponse<String> step2 = world.hr.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(step2.statusCode()).as(step2.body()).isEqualTo(200);
    assertThat(fx.read(step2).get("status").asString()).isEqualTo("APPROVED");
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(4.0);
  }

  @Test
  void nonAnnualLeaveDoesNotDeduct() {
    world.setBalance(world.staff.id(), 2026, "12", "1");
    JsonNode created = world.submitted(world.unpaidId, "5");
    String id = created.get("id").asString();

    HttpResponse<String> approved =
        world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}");

    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
    assertThat(fx.read(approved).get("status").asString()).isEqualTo("APPROVED");
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(1.0);
  }

  @Test
  void oneCompanyHrIsEnough() {
    ApiClient hr2 = fx.userWithRole(world.company, "HR");
    configureCompanyHrRoute();
    JsonNode created = world.submitted(world.annualId, "1");
    String id = created.get("id").asString();
    assertThat(pendingIds(world.hr)).contains(id);
    assertThat(pendingIds(hr2)).contains(id);

    HttpResponse<String> approved = world.hr.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
    assertThat(pendingIds(hr2)).doesNotContain(id);
  }

  // ------------------------------------------------------------------------------- AC6

  @Test
  void rejectNeedsReason() {
    JsonNode created = world.submitted(world.annualId, "1");
    String id = created.get("id").asString();

    assertThat(
            world
                .managerClient
                .post("/api/v1/requests/" + id + "/reject", "{\"reason\":\"   \"}")
                .statusCode())
        .isEqualTo(400);
    String tooLong = "x".repeat(501);
    assertThat(
            world
                .managerClient
                .post("/api/v1/requests/" + id + "/reject", fx.write(Map.of("reason", tooLong)))
                .statusCode())
        .isEqualTo(400);
    assertThat(fx.read(world.staffClient.get("/api/v1/requests/" + id)).get("status").asString())
        .isEqualTo("PENDING");
  }

  @Test
  void rejectsWithReason() {
    world.setBalance(world.staff.id(), 2026, "12", "3");
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();

    HttpResponse<String> rejected =
        world.managerClient.post(
            "/api/v1/requests/" + id + "/reject", "{\"reason\":\"Trùng lịch họp\"}");

    assertThat(rejected.statusCode()).as(rejected.body()).isEqualTo(200);
    JsonNode body = fx.read(rejected);
    assertThat(body.get("status").asString()).isEqualTo("REJECTED");
    assertThat(body.get("steps").get(0).get("reason").asString()).isEqualTo("Trùng lịch họp");
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(3.0);
    assertThat(events.of(RequestDecided.class))
        .anySatisfy(e -> {
          assertThat(e.requestId().toString()).isEqualTo(id);
          assertThat(e.outcome()).isEqualTo(RequestDecided.Outcome.REJECTED);
        });
  }

  // ------------------------------------------------------------------------------- AC7

  @Test
  void strangerCannotDecide() {
    JsonNode created = world.submitted(world.annualId, "1");
    String id = created.get("id").asString();
    WorkflowFixture.Person colleague =
        fx.newPerson(
            world.company, world.unit, "Trần Đồng Nghiệp", "Nhân viên", world.manager.id());
    ApiClient colleagueClient = fx.login(colleague.email());

    HttpResponse<String> sameCompany =
        colleagueClient.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(sameCompany.statusCode()).isEqualTo(403);
    assertThat(fx.read(sameCompany).get("detail").asString()).contains("Không có quyền");
    assertThat(
            colleagueClient
                .post("/api/v1/requests/" + id + "/reject", "{\"reason\":\"Không hợp lệ\"}")
                .statusCode())
        .isEqualTo(403);

    String otherCompany = fx.newCompany();
    ApiClient otherHr = fx.userWithRole(otherCompany, "HR");
    assertThat(otherHr.post("/api/v1/requests/" + id + "/approve", "{}").statusCode())
        .isEqualTo(404);
  }

  @Test
  void decidedRequestIsFinal() {
    world.setBalance(world.staff.id(), 2026, "12", "0");
    JsonNode created = world.submitted(world.annualId, "2");
    String id = created.get("id").asString();
    assertThat(world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}").statusCode())
        .isEqualTo(200);

    assertThat(world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}").statusCode())
        .isEqualTo(409);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(2.0);
  }

  @Test
  void concurrentDecisionsDeductOnce() throws Exception {
    world.setBalance(world.staff.id(), 2026, "12", "0");
    ApiClient hr2 = fx.userWithRole(world.company, "HR");
    configureCompanyHrRoute();
    JsonNode created = world.submitted(world.annualId, "3");
    String id = created.get("id").asString();

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch go = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Future<Integer> f1 =
          pool.submit(() -> {
            ready.countDown();
            go.await();
            return world.hr.post("/api/v1/requests/" + id + "/approve", "{}").statusCode();
          });
      Future<Integer> f2 =
          pool.submit(() -> {
            ready.countDown();
            go.await();
            return hr2.post("/api/v1/requests/" + id + "/approve", "{}").statusCode();
          });
      ready.await();
      go.countDown();
      List<Integer> codes = List.of(f1.get(), f2.get());
      assertThat(codes).containsExactlyInAnyOrder(200, 409);
    }
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(3.0);
  }

  // ------------------------------------------------------------------------------- helpers

  private List<String> pendingIds(ApiClient client) {
    JsonNode page =
        fx.read(client.get("/api/v1/companies/" + world.company + "/requests/pending-approval"));
    List<String> ids = new java.util.ArrayList<>();
    page.get("content").forEach(r -> ids.add(r.get("id").asString()));
    return ids;
  }

  private void configureTwoSteps() {
    configureSteps(
        List.of(Map.of("approverKind", "DIRECT_MANAGER"), Map.of("approverKind", "COMPANY_HR")));
  }

  private void configureCompanyHrRoute() {
    configureSteps(List.of(Map.of("approverKind", "COMPANY_HR")));
  }

  private void configureSteps(List<Map<String, Object>> steps) {
    JsonNode type = fx.read(world.hr.get("/api/v1/request-types/" + world.annualId));
    Map<String, Object> all = json.convertValue(type, Map.class);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", all.get("name"));
    body.put("description", all.get("description"));
    body.put("fields", all.get("fields"));
    body.put("steps", steps);
    body.put("version", all.get("version"));
    HttpResponse<String> saved =
        world.hr.put("/api/v1/request-types/" + world.annualId, fx.write(body));
    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
