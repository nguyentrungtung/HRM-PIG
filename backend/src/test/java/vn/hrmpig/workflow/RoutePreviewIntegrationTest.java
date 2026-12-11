package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

/**
 * Route preview (TASK-026 AC4–AC8) over real HTTP and PostgreSQL: unit heads and direct managers
 * from the organization and employee modules, approvers from identity.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class RoutePreviewIntegrationTest extends IntegrationTestSupport {

  private static final String ANNUAL_LEAVE = "Nghỉ phép năm";
  private static final String DAYS = "Số ngày nghỉ";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private WorkflowFixture fx;
  private String company;
  private ApiClient hr;
  private String annual;
  private String daysField;

  @BeforeEach
  void companyWithHr() {
    fx =
        new WorkflowFixture(port, json, accounts, passwordEncoder, organization.groupId(), owner());
    company = fx.newCompany();
    hr = fx.userWithRole(company, "HR");
    annual = fx.typeId(hr, company, ANNUAL_LEAVE);
    daysField = twoStepRoute();
  }

  @AfterEach
  void logout() {
    fx.close();
  }

  @Test
  void previewsRouteForEmployee() {
    String division = fx.newUnit(company, "Khối Kinh doanh", null);
    String sales = fx.newUnit(company, "Phòng Bán hàng", division);
    String boss = fx.newPerson(company, division, "Trần Giám Đốc", "Nhân viên", null).id();
    String head = fx.newPerson(company, sales, "Lê Trưởng Phòng", "Nhân viên", null).id();
    String lead = fx.newPerson(company, sales, "Phạm Trưởng Nhóm", "Nhân viên", null).id();
    fx.setHead(company, division, boss);
    fx.setHead(company, sales, head);
    String managed = fx.newPerson(company, sales, "Ngô Có Quản Lý", "Nhân viên", lead).id();

    // AC5: 5 days → the direct manager, then the head of the parent unit
    JsonNode longLeave = preview(managed, "5");
    assertStep(longLeave.get(0), "ASSIGNED", "NONE", "Phạm Trưởng Nhóm");
    assertStep(longLeave.get(1), "ASSIGNED", "NONE", "Trần Giám Đốc");

    // AC4: 2 days → the conditional step is skipped
    JsonNode shortLeave = preview(managed, "2");
    assertStep(shortLeave.get(0), "ASSIGNED", "NONE", "Phạm Trưởng Nhóm");
    assertThat(shortLeave.get(1).get("outcome").asString()).isEqualTo("SKIPPED");
    assertThat(shortLeave.get(1).get("note").asString()).isEqualTo("CONDITION_NOT_MET");
    assertThat(shortLeave.get(1).get("approvers")).isEmpty();

    // AC8: no direct manager → the head of the unit
    String unmanaged = fx.newPerson(company, sales, "Vũ Không Quản Lý", "Nhân viên", null).id();
    assertStep(preview(unmanaged, "2").get(0), "ASSIGNED", "FROM_UNIT_HEAD", "Lê Trưởng Phòng");

    // AC6: the head of the unit sends → one level up the tree
    JsonNode byHead = preview(head, "5");
    assertStep(byHead.get(0), "ASSIGNED", "ESCALATED", "Trần Giám Đốc");

    // AC6/AC7: the top head sends → nobody above, company HR (never the sender)
    JsonNode byBoss = preview(boss, "5");
    for (JsonNode step : byBoss) {
      assertThat(step.get("companyHr").asBoolean()).isTrue();
      assertThat(step.get("outcome").asString()).isEqualTo("ASSIGNED");
      assertThat(step.get("approvers")).isNotEmpty();
      step.get("approvers")
          .forEach(a -> assertThat(a.get("employeeId").asString("")).isNotEqualTo(boss));
    }
  }

  @Test
  void previewRefusesOutsidersAndEmployees() {
    String unit = fx.newUnit(company, "Phòng Hành chính", null);
    String other = fx.newCompany();
    String outsider =
        fx.newPerson(other, fx.newUnit(other, "Phòng Khác", null), "Người Ngoài", "Nhân viên", null)
            .id();
    WorkflowFixture.Person worker = fx.newPerson(company, unit, "Đỗ Nhân Viên", "Nhân viên", null);

    HttpResponse<String> foreign = hr.post(previewPath(), fx.write(request(outsider, "1")));
    assertThat(foreign.statusCode()).as(foreign.body()).isEqualTo(422);
    assertThat(foreign.body()).contains("WORKFLOW_INVALID_EMPLOYEE");

    HttpResponse<String> missing = hr.post(previewPath(), "{\"values\":{}}");
    assertThat(missing.statusCode()).as(missing.body()).isEqualTo(400);

    ApiClient employee = fx.login(worker.email());
    HttpResponse<String> refused =
        employee.post(previewPath(), fx.write(request(worker.id(), "1")));
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(403);
  }

  /** Annual leave: direct manager, then the parent unit head when more than 3 days (AC3). */
  @SuppressWarnings("unchecked")
  private String twoStepRoute() {
    JsonNode type = fx.read(hr.get("/api/v1/request-types/" + annual));
    String days = null;
    for (JsonNode field : type.get("fields")) {
      if (field.get("label").asString().equals(DAYS)) {
        days = field.get("id").asString();
      }
    }
    assertThat(days).isNotNull();
    Map<String, Object> condition = new LinkedHashMap<>();
    condition.put("fieldId", days);
    condition.put("operator", "GT");
    condition.put("value", "3");
    List<Map<String, Object>> steps = new ArrayList<>();
    steps.add(step("DIRECT_MANAGER", null));
    steps.add(step("PARENT_UNIT_HEAD", condition));
    Map<String, Object> all = json.convertValue(type, Map.class);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", all.get("name"));
    body.put("description", all.get("description"));
    body.put("fields", all.get("fields"));
    body.put("steps", steps);
    body.put("version", all.get("version"));
    HttpResponse<String> saved = hr.put("/api/v1/request-types/" + annual, fx.write(body));
    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    return days;
  }

  private JsonNode preview(String employeeId, String days) {
    HttpResponse<String> response = hr.post(previewPath(), fx.write(request(employeeId, days)));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    JsonNode steps = fx.read(response).get("steps");
    assertThat(steps).hasSize(2);
    return steps;
  }

  private Map<String, Object> request(String employeeId, String days) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("employeeId", employeeId);
    body.put("values", Map.of(daysField, days));
    return body;
  }

  private String previewPath() {
    return "/api/v1/request-types/" + annual + "/route-preview";
  }

  private static Map<String, Object> step(String kind, Map<String, Object> condition) {
    Map<String, Object> step = new LinkedHashMap<>();
    step.put("approverKind", kind);
    step.put("approverEmployeeId", null);
    step.put("condition", condition);
    return step;
  }

  private static void assertStep(JsonNode step, String outcome, String note, String approver) {
    assertThat(step.get("outcome").asString()).as(step.toString()).isEqualTo(outcome);
    assertThat(step.get("note").asString()).as(step.toString()).isEqualTo(note);
    assertThat(step.get("approvers")).hasSize(1);
    assertThat(step.get("approvers").get(0).get("name").asString()).isEqualTo(approver);
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
