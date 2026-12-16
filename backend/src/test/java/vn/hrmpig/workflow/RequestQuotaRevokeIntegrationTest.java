package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.workflow.WorkflowFacade.ApprovedRequest;

/** TASK-036 AC16 (monthly quota tag), AC36 (revoke an approved request), approved requests read. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@Import(RecordedEvents.class)
class RequestQuotaRevokeIntegrationTest extends IntegrationTestSupport {

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RecordedEvents events;
  @Autowired private WorkflowFacade workflow;
  @Autowired private CurrentTenant currentTenant;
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
  void requestsOverTheMonthlyQuotaAreTaggedNotRefused() {
    // AC16: quota 1 a month; the second request of March is still created, tagged 2/1
    world.setBalance(world.staff.id(), 2026, "12", "0");
    JsonNode type = setQuota(world.annualId, 1);
    assertThat(type.get("monthlyQuota").asInt()).isEqualTo(1);

    JsonNode first = world.submitted(world.annualId, "2");
    JsonNode second = world.submitted(world.annualId, "2");

    assertThat(first.get("quotaSeq").asInt()).isEqualTo(1);
    assertThat(first.get("quotaLimit").asInt()).isEqualTo(1);
    assertThat(second.get("quotaSeq").asInt()).isEqualTo(2);
    JsonNode pending =
        fx.read(
                world.managerClient.get(
                    "/api/v1/companies/" + world.company + "/requests/pending-approval"))
            .get("content");
    assertThat(pending)
        .anySatisfy(r -> {
          assertThat(r.get("id").asString()).isEqualTo(second.get("id").asString());
          assertThat(r.get("quotaSeq").asInt()).isEqualTo(2);
          assertThat(r.get("quotaLimit").asInt()).isEqualTo(1);
        });

    // a cancelled request no longer counts
    assertThat(
            world
                .staffClient
                .post("/api/v1/requests/" + second.get("id").asString() + "/cancel", "{}")
                .statusCode())
        .isEqualTo(200);
    assertThat(world.submitted(world.annualId, "2").get("quotaSeq").asInt()).isEqualTo(2);

    // a type without a quota tags nothing
    assertThat(world.submitted(world.unpaidId, "1").get("quotaSeq").isNull()).isTrue();
  }

  @Test
  void hrRevokesApprovedLeaveWithReasonAndDaysComeBack() {
    // AC36
    world.setBalance(world.staff.id(), 2026, "12", "0");
    String id = world.submitted(world.annualId, "2").get("id").asString();
    String url = "/api/v1/requests/" + id + "/revoke";
    assertThat(world.hr.post(url, "{\"reason\":\"x\"}").statusCode()).isEqualTo(409);
    approve(id);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(2.0);

    assertThat(world.managerClient.post(url, "{\"reason\":\"Sai ngày\"}").statusCode())
        .isEqualTo(403);
    // a timesheet editor whose data scope is another unit cannot revoke this unit's request
    String elsewhere = fx.newUnit(world.company, "Chi nhánh khác", null);
    WorkflowFixture.Person unitHr =
        fx.newPerson(world.company, elsewhere, "Lê Nhân Sự", "Nhân viên", null);
    String unitRole = UUID.randomUUID().toString();
    JdbcTemplate db = owner();
    db.update(
        "insert into iam_role (id, group_id, company_id, name, scope, created_at, updated_at)"
            + " values (?::uuid, ?, ?::uuid, 'HR chi nhánh', 'UNIT', now(), now())",
        unitRole,
        organization.groupId(),
        world.company);
    db.update(
        "insert into iam_role_permission (role_id, feature, action)"
            + " values (?::uuid, 'TIMESHEETS', 'UPDATE')",
        unitRole);
    db.update(
        "update iam_role_assignment set role_id = ?::uuid, unit_id = ?::uuid where account_id ="
            + " (select id from iam_account where email = ?)",
        unitRole,
        elsewhere,
        unitHr.email());
    assertThat(fx.login(unitHr.email()).post(url, "{\"reason\":\"Sai ngày\"}").statusCode())
        .isEqualTo(403);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(2.0);
    assertThat(world.hr.post(url, "{\"reason\":\"  \"}").statusCode()).isEqualTo(400);
    HttpResponse<String> revoked = world.hr.post(url, "{\"reason\":\"Nhân viên vẫn đi làm\"}");

    assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(200);
    JsonNode body = fx.read(revoked);
    assertThat(body.get("status").asString()).isEqualTo("REVOKED");
    assertThat(body.get("revokeReason").asString()).isEqualTo("Nhân viên vẫn đi làm");
    assertThat(body.get("revokedByName").asString()).isNotBlank();
    assertThat(world.used(world.staff.id(), 2026)).isZero();
    assertThat(events.of(RequestDecided.class))
        .anySatisfy(e -> {
          assertThat(e.requestId().toString()).isEqualTo(id);
          assertThat(e.outcome()).isEqualTo(RequestDecided.Outcome.REVOKED);
        });
    assertThat(world.hr.post(url, "{\"reason\":\"lần hai\"}").statusCode()).isEqualTo(409);
  }

  @Test
  void approvedRequestsCarryTheirSystemValuesForTheTimesheet() {
    world.setBalance(world.staff.id(), 2026, "12", "0");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(world.annualId, RequestWorld.PERIOD), "2026-03-02/2026-03-03");
    values.put(world.fieldId(world.annualId, RequestWorld.FROM_SESSION), "Chiều");
    values.put(world.fieldId(world.annualId, RequestWorld.TO_SESSION), "Sáng");
    values.put(world.fieldId(world.annualId, RequestWorld.DAYS), "1");
    HttpResponse<String> sent = world.submit(world.staffClient, world.body(world.annualId, values));
    assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
    String approvedId = fx.read(sent).get("id").asString();
    approve(approvedId);
    world.submitted(world.unpaidId, "1");

    List<ApprovedRequest> found =
        currentTenant.callAs(
            TenantContext.wholeGroup(organization.groupId()),
            () ->
                workflow.approvedRequests(
                    java.util.UUID.fromString(world.company),
                    LocalDate.of(2026, 3, 1),
                    LocalDate.of(2026, 3, 31)));

    assertThat(found).hasSize(1);
    ApprovedRequest leave = found.getFirst();
    assertThat(leave.requestId().toString()).isEqualTo(approvedId);
    assertThat(leave.employeeId().toString()).isEqualTo(world.staff.id());
    assertThat(leave.templateCode()).isEqualTo("ANNUAL_LEAVE");
    assertThat(leave.from()).isEqualTo(LocalDate.of(2026, 3, 2));
    assertThat(leave.to()).isEqualTo(LocalDate.of(2026, 3, 3));
    assertThat(leave.fromHalf()).isEqualTo(WorkdayCalendarPort.Half.AFTERNOON);
    assertThat(leave.toHalf()).isEqualTo(WorkdayCalendarPort.Half.MORNING);
  }

  private void approve(String id) {
    HttpResponse<String> approved =
        world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
  }

  private JsonNode setQuota(String typeId, int quota) {
    JsonNode type = fx.read(world.hr.get("/api/v1/request-types/" + typeId));
    @SuppressWarnings("unchecked")
    Map<String, Object> all = json.convertValue(type, Map.class);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", all.get("name"));
    body.put("description", all.get("description"));
    body.put("fields", all.get("fields"));
    body.put("steps", all.get("steps"));
    body.put("monthlyQuota", quota);
    body.put("version", all.get("version"));
    HttpResponse<String> saved = world.hr.put("/api/v1/request-types/" + typeId, fx.write(body));
    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    return fx.read(saved);
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
