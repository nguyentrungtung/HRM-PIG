package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/** US-13 (TASK-028): sending requests over real HTTP and PostgreSQL. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@Import(RecordedEvents.class)
class RequestSubmitIntegrationTest extends IntegrationTestSupport {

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

  // ------------------------------------------------------------------------------- AC1

  @Test
  void submitsLeaveWithinBalance() {
    world.setBalance(world.staff.id(), 2026, "12", "4");

    JsonNode request = world.submitted(world.annualId, "2");

    assertThat(request.get("status").asString()).isEqualTo("PENDING");
    assertThat(request.get("currentStep").asInt()).isEqualTo(1);
    assertThat(request.get("days").asDouble()).isEqualTo(2.0);
    JsonNode first = request.get("steps").get(0);
    assertThat(first.get("state").asString()).isEqualTo("PENDING");
    assertThat(first.get("approvers").get(0).get("name").asString()).isEqualTo("Lê Quản Lý");
    List<RequestSubmitted> sent = events.of(RequestSubmitted.class);
    assertThat(sent)
        .anySatisfy(e -> {
          assertThat(e.requestId().toString()).isEqualTo(request.get("id").asString());
          assertThat(e.approverAccountIds()).hasSize(1);
        });
    // nothing is deducted until the last approval (BR-13)
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(4.0);
  }

  // ------------------------------------------------------------------- TASK-036 AC25

  @Test
  void countsLeaveDaysBySession() {
    world.setBalance(world.staff.id(), 2026, "12", "0");
    Map<String, Object> values = values("2026-11-10/2026-11-12", "5");
    values.put(world.fieldId(world.annualId, RequestWorld.FROM_SESSION), "Chiều");
    values.put(world.fieldId(world.annualId, RequestWorld.TO_SESSION), "Sáng");

    HttpResponse<String> response =
        world.submit(world.staffClient, world.body(world.annualId, values));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    JsonNode request = fx.read(response);
    // Tue afternoon 0.5 + Wed 1 + Thu morning 0.5: the server ignores the typed 5
    assertThat(request.get("days").asDouble()).isEqualTo(2.0);
    assertThat(request.get("values").toString()).contains("Chiều").contains("Sáng");

    Map<String, Object> backwards = values("2026-11-10/2026-11-10", "1");
    backwards.put(world.fieldId(world.annualId, RequestWorld.FROM_SESSION), "Chiều");
    backwards.put(world.fieldId(world.annualId, RequestWorld.TO_SESSION), "Sáng");
    assertInvalid(backwards);
  }

  // ------------------------------------------------------------------------------- AC2

  @Test
  void refusesLeaveOverBalance() {
    world.setBalance(world.staff.id(), 2026, "12", "11");

    HttpResponse<String> response =
        world.submit(world.staffClient, world.leaveBody(world.annualId, "2"));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(422);
    JsonNode problem = fx.read(response);
    assertThat(problem.get("code").asString()).isEqualTo("WORKFLOW_LEAVE_EXCEEDED");
    assertThat(problem.get("remaining").asDouble()).isEqualTo(1.0);
    assertThat(fx.read(world.staffClient.get(mine())).get("content")).isEmpty();
  }

  @Test
  void leaveBoundaryAndUnpaid() {
    world.setBalance(world.staff.id(), 2026, "12", "10");

    HttpResponse<String> exact =
        world.submit(world.staffClient, world.leaveBody(world.annualId, "2"));
    HttpResponse<String> half =
        world.submit(world.staffClient, world.leaveBody(world.annualId, "2.5"));
    HttpResponse<String> unpaid =
        world.submit(world.staffClient, world.leaveBody(world.unpaidId, "30"));

    assertThat(exact.statusCode()).as(exact.body()).isEqualTo(201);
    assertThat(half.statusCode()).as(half.body()).isEqualTo(422);
    assertThat(fx.read(half).get("code").asString()).isEqualTo("WORKFLOW_LEAVE_EXCEEDED");
    assertThat(unpaid.statusCode()).as(unpaid.body()).isEqualTo(201);
  }

  @Test
  void defaultsToTwelveDaysWithoutBalanceRow() {
    HttpResponse<String> twelve =
        world.submit(world.staffClient, world.leaveBody(world.annualId, "12"));
    HttpResponse<String> over =
        world.submit(world.staffClient, world.leaveBody(world.annualId, "12.5"));

    assertThat(twelve.statusCode()).as(twelve.body()).isEqualTo(201);
    assertThat(over.statusCode()).as(over.body()).isEqualTo(422);
    assertThat(fx.read(over).get("remaining").asDouble()).isEqualTo(12.0);
  }

  // ------------------------------------------------------------------------------- values

  @Test
  void validatesFieldValues() {
    assertInvalid(values(null, "1"));
    assertInvalid(values("2026-03-02/2026-03-03", null));
    assertInvalid(values("2026-03-02/2026-03-03", "abc"));
    assertInvalid(values("2026-03-02/2026-03-03", "1.3"));
    assertInvalid(values("2026-03-02/2026-03-03", "0"));
    assertInvalid(values("2026-03-02/2026-03-03", "-1"));
    assertInvalid(values("2026-03-05/2026-03-02", "1"));
    assertInvalid(values("2026-03-02", "1"));
    assertInvalid(values("not-a-date/2026-03-02", "1"));
    Map<String, Object> unknown = values("2026-03-02/2026-03-03", "1");
    unknown.put("00000000-0000-7000-8000-000000000001", "x");
    assertInvalid(unknown);
    assertThat(world.fieldId(world.annualId, RequestWorld.PERIOD))
        .isNotEqualTo(world.fieldId(world.annualId, RequestWorld.DAYS));
  }

  @Test
  void validatesChoicesAndInactiveTypes() {
    String statutory = fx.typeId(world.hr, world.company, "Nghỉ chế độ");
    Map<String, Object> bad = new LinkedHashMap<>();
    bad.put(world.fieldId(statutory, "Loại chế độ"), "Khác");
    bad.put(world.fieldId(statutory, RequestWorld.PERIOD), "2026-03-02/2026-03-03");
    bad.put(world.fieldId(statutory, RequestWorld.DAYS), "2");

    HttpResponse<String> badChoice = world.submit(world.staffClient, world.body(statutory, bad));

    assertThat(badChoice.statusCode()).as(badChoice.body()).isEqualTo(422);
    assertThat(fx.read(badChoice).get("code").asString()).isEqualTo("WORKFLOW_INVALID_VALUE");
    bad.put(world.fieldId(statutory, "Loại chế độ"), "Ốm đau");
    assertThat(world.submit(world.staffClient, world.body(statutory, bad)).statusCode())
        .isEqualTo(201);

    assertThat(world.hr.post("/api/v1/request-types/" + statutory + "/deactivate", "").statusCode())
        .isEqualTo(200);
    HttpResponse<String> inactive = world.submit(world.staffClient, world.body(statutory, bad));
    assertThat(inactive.statusCode()).as(inactive.body()).isEqualTo(422);
    assertThat(fx.read(inactive).get("code").asString()).isEqualTo("WORKFLOW_TYPE_INACTIVE");
  }

  // ------------------------------------------------------------------------------- route

  @Test
  void refusesWhenNoApprover() {
    String lonely = fx.newCompany();
    String unit = fx.newUnit(lonely, "Phòng trống", null);
    WorkflowFixture.Person person = fx.newPerson(lonely, unit, "Vũ Một Mình", "Nhân viên", null);
    ApiClient client = fx.login(person.email());
    String type = fx.typeId(fx.admin, lonely, "Nghỉ phép năm");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(fieldIn(lonely, type, RequestWorld.PERIOD), "2026-03-02/2026-03-03");
    values.put(fieldIn(lonely, type, RequestWorld.DAYS), "1");

    HttpResponse<String> response =
        client.post("/api/v1/companies/" + lonely + "/requests", world.body(type, values));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(422);
    assertThat(fx.read(response).get("code").asString()).isEqualTo("WORKFLOW_NO_APPROVER");
  }

  @Test
  void keepsSnapshotAfterConfigChange() {
    JsonNode request = world.submitted(world.annualId, "1");
    final String id = request.get("id").asString();
    JsonNode type = fx.read(world.hr.get("/api/v1/request-types/" + world.annualId));
    Map<String, Object> all = json.convertValue(type, Map.class);
    List<Map<String, Object>> fields = (List<Map<String, Object>>) all.get("fields");
    for (Map<String, Object> field : fields) {
      if ("Lý do".equals(field.get("label"))) {
        field.put("label", "Lý do nghỉ phép");
      }
    }
    Map<String, Object> step = new LinkedHashMap<>();
    step.put("approverKind", "COMPANY_HR");
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", all.get("name"));
    body.put("description", all.get("description"));
    body.put("fields", fields);
    body.put("steps", List.of(step));
    body.put("version", all.get("version"));
    assertThat(world.hr.put("/api/v1/request-types/" + world.annualId, fx.write(body)).statusCode())
        .isEqualTo(200);

    JsonNode after = fx.read(world.staffClient.get("/api/v1/requests/" + id));

    assertThat(after.get("steps")).hasSize(1);
    assertThat(after.get("steps").get(0).get("kind").asString()).isEqualTo("DIRECT_MANAGER");
    assertThat(after.get("steps").get(0).get("approvers").get(0).get("name").asString())
        .isEqualTo("Lê Quản Lý");
    List<String> labels = new java.util.ArrayList<>();
    after.get("values").forEach(v -> labels.add(v.get("label").asString()));
    assertThat(labels).contains(RequestWorld.PERIOD, RequestWorld.DAYS);
    assertThat(labels).doesNotContain("Lý do nghỉ phép");
  }

  // ------------------------------------------------------------------------------- rights

  @Test
  void submitNeedsRightAndEmployee() {
    // HR holds no REQUESTS:CREATE
    assertThat(world.submit(world.hr, world.leaveBody(world.annualId, "1")).statusCode())
        .isEqualTo(403);
    // an account with the right but no employee record in the company
    ApiClient noRecord = fx.userWithRole(world.company, "Nhân viên");
    HttpResponse<String> response = world.submit(noRecord, world.leaveBody(world.annualId, "1"));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(422);
    assertThat(fx.read(response).get("code").asString()).isEqualTo("WORKFLOW_INVALID_EMPLOYEE");
    // nobody logged in
    assertThat(new ApiClient(port).get(mine()).statusCode()).isEqualTo(401);
  }

  // ------------------------------------------------------------------------------- helpers

  private void assertInvalid(Map<String, Object> values) {
    HttpResponse<String> response =
        world.submit(world.staffClient, world.body(world.annualId, values));
    assertThat(response.statusCode()).as(response.body() + " for " + values).isEqualTo(422);
    assertThat(fx.read(response).get("code").asString()).isEqualTo("WORKFLOW_INVALID_VALUE");
  }

  private Map<String, Object> values(String period, String days) {
    Map<String, Object> values = new LinkedHashMap<>();
    if (period != null) {
      values.put(world.fieldId(world.annualId, RequestWorld.PERIOD), period);
    }
    if (days != null) {
      values.put(world.fieldId(world.annualId, RequestWorld.DAYS), days);
    }
    return values;
  }

  private String fieldIn(String company, String typeId, String label) {
    JsonNode type = fx.read(fx.admin.get("/api/v1/request-types/" + typeId));
    for (JsonNode field : type.get("fields")) {
      if (field.get("label").asString().equals(label)) {
        return field.get("id").asString();
      }
    }
    throw new AssertionError("no field " + label + " in " + company);
  }

  private String mine() {
    return "/api/v1/companies/" + world.company + "/requests/mine";
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
