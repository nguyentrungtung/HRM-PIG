package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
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
import vn.hrmpig.workflow.internal.service.RequestTypeTemplateService;

/** US-11, US-12 (TASK-026): request types and their routes over real HTTP and PostgreSQL. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class RequestTypeIntegrationTest extends IntegrationTestSupport {

  private static final List<String> TEMPLATES =
      List.of(
          "Nghỉ phép năm",
          "Nghỉ không lương",
          "Nghỉ chế độ",
          "Đi muộn/về sớm",
          "Giải trình chấm công",
          "Làm thêm giờ",
          "Công tác",
          "Tạm ứng mua sắm",
          "Công văn đi",
          "Đặt phòng họp",
          "Duyệt kỳ lương");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private RequestTypeTemplateService templates;
  @MockitoBean private JavaMailSender mail;

  private WorkflowFixture fx;
  private String company;
  private ApiClient hr;

  @BeforeEach
  void companyWithHr() {
    fx =
        new WorkflowFixture(port, json, accounts, passwordEncoder, organization.groupId(), owner());
    company = fx.newCompany();
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void logout() {
    fx.close();
  }

  // ------------------------------------------------------------------------------- AC1

  @Test
  void newCompanyGetsTemplateTypes() {
    JsonNode types = fx.read(hr.get(typesOf(company)));

    List<String> names = new ArrayList<>();
    types.forEach(t -> names.add(t.get("name").asString()));
    assertThat(names).containsExactlyInAnyOrderElementsOf(TEMPLATES);
    for (JsonNode type : types) {
      assertThat(type.get("status").asString()).isEqualTo("ACTIVE");
      assertThat(type.get("templateCode").isNull()).isFalse();
      assertThat(type.get("steps")).hasSize(1);
      assertThat(type.get("steps").get(0).get("approverKind").asString())
          .isEqualTo("DIRECT_MANAGER");
    }
    JsonNode annual = find(types, "Nghỉ phép năm");
    assertThat(labels(annual)).contains("Số ngày nghỉ");
    assertThat(field(annual, "Số ngày nghỉ").get("type").asString()).isEqualTo("NUMBER");
    assertThat(field(annual, "Số ngày nghỉ").get("system").asBoolean()).isTrue();
  }

  @Test
  void startupBackfillIsIdempotent() {
    owner().update("delete from wf_request_type where company_id = ?::uuid", company);

    templates.run(null);
    templates.run(null);

    assertThat(fx.read(hr.get(typesOf(company)))).hasSize(TEMPLATES.size());
  }

  // ------------------------------------------------------------------------------- AC2

  @Test
  void employeeSeesTypeOnlyAfterActivation() {
    ApiClient employee = fx.userWithRole(company, "Nhân viên");
    JsonNode created = created(device());
    String id = created.get("id").asString();

    assertThat(created.get("status").asString()).isEqualTo("INACTIVE");
    assertThat(created.get("fields")).hasSize(2);
    assertThat(field(created, "Mô tả").get("required").asBoolean()).isTrue();
    assertThat(field(created, "Đính kèm").get("type").asString()).isEqualTo("FILE");
    assertThat(names(employee.get(typesOf(company) + "?status=ACTIVE")))
        .doesNotContain("Đề nghị cấp thiết bị");

    HttpResponse<String> activated = hr.post("/api/v1/request-types/" + id + "/activate", "{}");

    assertThat(activated.statusCode()).as(activated.body()).isEqualTo(200);
    assertThat(names(employee.get(typesOf(company) + "?status=ACTIVE")))
        .contains("Đề nghị cấp thiết bị");
    assertThat(employee.get("/api/v1/request-types/" + id).statusCode()).isEqualTo(200);
  }

  @Test
  void activationNeedsOneStep() {
    Map<String, Object> body = device();
    body.put("steps", List.of());
    String id = created(body).get("id").asString();

    HttpResponse<String> refused = hr.post("/api/v1/request-types/" + id + "/activate", "{}");

    assertThat(refused.statusCode()).isEqualTo(422);
    assertThat(refused.body()).contains("WORKFLOW_ROUTE_REQUIRED");
  }

  // ------------------------------------------------------------------------------- AC3

  @Test
  void templateTypeCanOnlyBeDeactivated() {
    String trip = fx.typeId(hr, company, "Công tác");

    HttpResponse<String> refused = hr.delete("/api/v1/request-types/" + trip);
    HttpResponse<String> deactivated =
        hr.post("/api/v1/request-types/" + trip + "/deactivate", "{}");

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body()).contains("WORKFLOW_TEMPLATE_NOT_DELETABLE");
    assertThat(deactivated.statusCode()).isEqualTo(200);
    assertThat(fx.read(deactivated).get("status").asString()).isEqualTo("INACTIVE");
    assertThat(names(hr.get(typesOf(company)))).contains("Công tác");
  }

  @Test
  void deletesUnusedCustomType() {
    String id = created(device()).get("id").asString();

    HttpResponse<String> deleted = hr.delete("/api/v1/request-types/" + id);

    assertThat(deleted.statusCode()).isEqualTo(204);
    assertThat(names(hr.get(typesOf(company)))).doesNotContain("Đề nghị cấp thiết bị");
  }

  // ------------------------------------------------------------------------------ AC11

  @Test
  void employeeCannotConfigure() {
    ApiClient employee = fx.userWithRole(company, "Nhân viên");
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    String inactive = created(device()).get("id").asString();

    assertThat(employee.post(typesOf(company), fx.write(device())).statusCode()).isEqualTo(403);
    assertThat(employee.put("/api/v1/request-types/" + annual, update(annual)).statusCode())
        .isEqualTo(403);
    assertThat(employee.delete("/api/v1/request-types/" + inactive).statusCode()).isEqualTo(403);
    assertThat(employee.post("/api/v1/request-types/" + inactive + "/activate", "{}").statusCode())
        .isEqualTo(403);
    assertThat(employee.get("/api/v1/request-types/" + inactive).statusCode()).isEqualTo(403);
    assertThat(names(employee.get(typesOf(company)))).doesNotContain("Đề nghị cấp thiết bị");
    assertThat(names(employee.get(typesOf(company)))).hasSize(TEMPLATES.size());
  }

  @Test
  void managerWithoutRightsCannotListOrConfigure() {
    ApiClient manager = fx.userWithRole(company, "Quản lý");

    assertThat(manager.get(typesOf(company)).statusCode()).isEqualTo(403);
    assertThat(manager.post(typesOf(company), fx.write(device())).statusCode()).isEqualTo(403);
  }

  @Test
  void templateRolesHoldRequestTypePermission() {
    Map<String, List<String>> held = new LinkedHashMap<>();
    for (JsonNode role : fx.read(fx.admin.get("/api/v1/companies/" + company + "/roles"))) {
      List<String> actions = new ArrayList<>();
      role.get("permissions")
          .forEach(p -> {
            if (p.get("feature").asString().equals("REQUEST_TYPES")) {
              actions.add(p.get("action").asString());
            }
          });
      held.put(role.get("name").asString(), actions);
    }

    assertThat(held.get("HR")).containsExactlyInAnyOrder("VIEW", "CREATE", "UPDATE", "DELETE");
    assertThat(held.get("Quản trị")).contains("VIEW", "CREATE", "UPDATE", "DELETE");
    assertThat(held.get("Quản lý")).isEmpty();
    assertThat(held.get("Nhân viên")).isEmpty();
  }

  @Test
  void otherCompanyCannotSeeTypes() {
    String other = fx.newCompany();
    ApiClient otherHr = fx.userWithRole(other, "HR");
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");

    assertThat(otherHr.get("/api/v1/request-types/" + annual).statusCode()).isEqualTo(404);
    assertThat(otherHr.put("/api/v1/request-types/" + annual, update(annual)).statusCode())
        .isEqualTo(404);
    assertThat(otherHr.get(typesOf(company)).statusCode()).isIn(403, 404);
  }

  // ------------------------------------------------------------------------------ AC12

  @Test
  void systemFieldsAreLocked() {
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    JsonNode type = fx.read(hr.get("/api/v1/request-types/" + annual));

    Map<String, Object> dropped = body(type);
    fields(dropped).removeIf(f -> "Số ngày nghỉ".equals(f.get("label")));
    Map<String, Object> retyped = body(type);
    fields(retyped).stream()
        .filter(f -> "Số ngày nghỉ".equals(f.get("label")))
        .forEach(f -> f.put("type", "TEXT"));

    for (Map<String, Object> changed : List.of(dropped, retyped)) {
      HttpResponse<String> refused = hr.put("/api/v1/request-types/" + annual, fx.write(changed));
      assertThat(refused.statusCode()).as(refused.body()).isEqualTo(422);
      assertThat(refused.body()).contains("WORKFLOW_SYSTEM_FIELD_LOCKED");
    }
  }

  @Test
  void addsFieldToTemplateType() {
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    Map<String, Object> changed = body(fx.read(hr.get("/api/v1/request-types/" + annual)));
    fields(changed).add(newField("Người bàn giao", "TEXT", false, List.of()));
    changed.put("name", "Nghỉ phép năm (2027)");

    HttpResponse<String> saved = hr.put("/api/v1/request-types/" + annual, fx.write(changed));

    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    assertThat(labels(fx.read(saved))).contains("Người bàn giao", "Số ngày nghỉ");
    assertThat(fx.read(saved).get("name").asString()).isEqualTo("Nghỉ phép năm (2027)");
    assertThat(fx.read(saved).get("templateCode").asString()).isEqualTo("ANNUAL_LEAVE");
  }

  @Test
  void removesAndReordersFields() {
    Map<String, Object> body = device();
    fields(body).add(newField("Ghi chú", "TEXT", false, List.of()));
    JsonNode type = created(body);
    String path = "/api/v1/request-types/" + type.get("id").asString();
    Map<String, Object> changed = body(type);
    fields(changed).removeFirst();

    HttpResponse<String> removed = hr.put(path, fx.write(changed));

    assertThat(removed.statusCode()).as(removed.body()).isEqualTo(200);
    assertThat(labels(fx.read(removed))).containsExactly("Đính kèm", "Ghi chú");

    Map<String, Object> reversed = body(fx.read(removed));
    Collections.reverse(fields(reversed));
    HttpResponse<String> reordered = hr.put(path, fx.write(reversed));

    assertThat(reordered.statusCode()).as(reordered.body()).isEqualTo(200);
    assertThat(labels(fx.read(reordered))).containsExactly("Ghi chú", "Đính kèm");
    long saved = fx.read(reordered).get("version").asLong();
    assertThat(saved).isGreaterThan(fx.read(removed).get("version").asLong());
    assertThat(fx.read(hr.get(path)).get("version").asLong()).isEqualTo(saved);
  }

  // ------------------------------------------------------------------------------ AC13

  @Test
  void refusesInvalidCondition() {
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    JsonNode type = fx.read(hr.get("/api/v1/request-types/" + annual));
    String reason = field(type, "Lý do").get("id").asString();
    String days = field(type, "Số ngày nghỉ").get("id").asString();

    for (Map<String, Object> condition :
        List.of(
            Map.<String, Object>of("fieldId", reason, "operator", "EQ", "value", "x"),
            Map.<String, Object>of("fieldId", days, "operator", "GT", "value", "abc"),
            Map.<String, Object>of(
                "fieldId", UUID.randomUUID().toString(), "operator", "GT", "value", "3"))) {
      Map<String, Object> changed = body(type);
      steps(changed).add(step("PARENT_UNIT_HEAD", null, condition));
      HttpResponse<String> refused = hr.put("/api/v1/request-types/" + annual, fx.write(changed));
      assertThat(refused.statusCode()).as(refused.body()).isEqualTo(422);
      assertThat(refused.body()).contains("WORKFLOW_INVALID_CONDITION");
      assertThat(fx.read(refused).get("step").asInt()).isEqualTo(2);
    }
  }

  @Test
  void savesConditionalStep() {
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    JsonNode type = fx.read(hr.get("/api/v1/request-types/" + annual));
    String days = field(type, "Số ngày nghỉ").get("id").asString();
    Map<String, Object> changed = body(type);
    steps(changed)
        .add(
            step(
                "PARENT_UNIT_HEAD", null, Map.of("fieldId", days, "operator", "GT", "value", "3")));

    HttpResponse<String> saved = hr.put("/api/v1/request-types/" + annual, fx.write(changed));

    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    JsonNode second = fx.read(saved).get("steps").get(1);
    assertThat(second.get("approverKind").asString()).isEqualTo("PARENT_UNIT_HEAD");
    assertThat(second.get("condition").get("fieldId").asString()).isEqualTo(days);
    assertThat(second.get("condition").get("value").asString()).isEqualTo("3");
  }

  // -------------------------------------------------------------------------- limits

  @Test
  void enforcesLimits() {
    Map<String, Object> blank = device();
    blank.put("name", " ");
    Map<String, Object> longName = device();
    longName.put("name", "x".repeat(101));
    Map<String, Object> tooManyFields = device();
    for (int i = 0; i < 29; i++) {
      fields(tooManyFields).add(newField("Trường " + i, "TEXT", false, List.of()));
    }
    Map<String, Object> tooManySteps = device();
    for (int i = 0; i < 10; i++) {
      steps(tooManySteps).add(step("COMPANY_HR", null, null));
    }
    Map<String, Object> emptyChoice = device();
    fields(emptyChoice).add(newField("Loại", "SELECT", true, List.of()));
    Map<String, Object> unknownEmployee = device();
    steps(unknownEmployee).add(step("EMPLOYEE", UUID.randomUUID().toString(), null));

    assertThat(hr.post(typesOf(company), fx.write(blank)).statusCode()).isEqualTo(400);
    assertThat(hr.post(typesOf(company), fx.write(longName)).statusCode()).isEqualTo(400);
    assertThat(hr.post(typesOf(company), fx.write(tooManyFields)).statusCode()).isEqualTo(400);
    assertThat(hr.post(typesOf(company), fx.write(tooManySteps)).statusCode()).isEqualTo(400);
    HttpResponse<String> choice = hr.post(typesOf(company), fx.write(emptyChoice));
    assertThat(choice.statusCode()).isEqualTo(422);
    assertThat(choice.body()).contains("WORKFLOW_INVALID_FIELD");
    HttpResponse<String> employee = hr.post(typesOf(company), fx.write(unknownEmployee));
    assertThat(employee.statusCode()).isEqualTo(422);
    assertThat(employee.body()).contains("WORKFLOW_INVALID_STEP");

    Map<String, Object> atLimit = device();
    atLimit.put("name", "y".repeat(100));
    for (int i = 0; i < 28; i++) {
      fields(atLimit).add(newField("Trường " + i, "TEXT", false, List.of()));
    }
    for (int i = 0; i < 9; i++) {
      steps(atLimit).add(step("COMPANY_HR", null, null));
    }
    HttpResponse<String> accepted = hr.post(typesOf(company), fx.write(atLimit));
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(201);
  }

  @Test
  void namedApproverComesWithName() {
    String unit = fx.newUnit(company, "Phòng Kế toán", null);
    String chief = fx.newPerson(company, unit, "Hoàng Kế Toán Trưởng", "Nhân viên", null).id();
    Map<String, Object> body = device();
    steps(body).add(step("EMPLOYEE", chief, null));

    JsonNode type = created(body);

    JsonNode named = null;
    for (JsonNode step : type.get("steps")) {
      if (step.get("approverKind").asString().equals("EMPLOYEE")) {
        named = step;
      }
    }
    assertThat(named).isNotNull();
    assertThat(named.get("approverEmployeeId").asString()).isEqualTo(chief);
    assertThat(named.get("approverName").asString()).isEqualTo("Hoàng Kế Toán Trưởng");
  }

  @Test
  void refusesDuplicateName() {
    Map<String, Object> body = device();
    body.put("name", "công TÁC");

    HttpResponse<String> refused = hr.post(typesOf(company), fx.write(body));

    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(refused.body()).contains("WORKFLOW_DUPLICATE_NAME");
  }

  @Test
  void rejectsStaleVersion() {
    String annual = fx.typeId(hr, company, "Nghỉ phép năm");
    String first = update(annual);

    assertThat(hr.put("/api/v1/request-types/" + annual, first).statusCode()).isEqualTo(200);
    HttpResponse<String> stale = hr.put("/api/v1/request-types/" + annual, first);

    assertThat(stale.statusCode()).isEqualTo(409);
    assertThat(stale.body()).contains("COMMON_CONFLICT");
  }

  // ------------------------------------------------------------------------ fixtures

  private static String typesOf(String companyId) {
    return "/api/v1/companies/" + companyId + "/request-types";
  }

  /** "Đề nghị cấp thiết bị": Mô tả (text, required) + Đính kèm (file), one step (AC2). */
  private Map<String, Object> device() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "Đề nghị cấp thiết bị");
    body.put("description", null);
    body.put(
        "fields",
        new ArrayList<>(
            List.of(
                newField("Mô tả", "TEXT", true, List.of()),
                newField("Đính kèm", "FILE", false, List.of()))));
    body.put("steps", new ArrayList<>(List.of(step("DIRECT_MANAGER", null, null))));
    return body;
  }

  private JsonNode created(Map<String, Object> body) {
    HttpResponse<String> created = hr.post(typesOf(company), fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created);
  }

  private String update(String id) {
    return fx.write(body(fx.read(hr.get("/api/v1/request-types/" + id))));
  }

  /** A request body that saves {@code type} unchanged. */
  @SuppressWarnings("unchecked")
  private Map<String, Object> body(JsonNode type) {
    Map<String, Object> all = (Map<String, Object>) copy(json.convertValue(type, Map.class));
    Map<String, Object> body = new LinkedHashMap<>();
    for (String key : List.of("name", "description", "fields", "steps", "version")) {
      body.put(key, all.get(key));
    }
    return body;
  }

  @SuppressWarnings("unchecked")
  private static Object copy(Object value) {
    if (value instanceof List<?> list) {
      List<Object> copied = new ArrayList<>();
      list.forEach(item -> copied.add(copy(item)));
      return copied;
    }
    if (value instanceof Map<?, ?> map) {
      Map<String, Object> copied = new LinkedHashMap<>();
      ((Map<String, Object>) map).forEach((k, v) -> copied.put(k, copy(v)));
      return copied;
    }
    return value;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> fields(Map<String, Object> body) {
    return (List<Map<String, Object>>) body.get("fields");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> steps(Map<String, Object> body) {
    return (List<Map<String, Object>>) body.get("steps");
  }

  private static Map<String, Object> newField(
      String label, String type, boolean required, List<String> options) {
    Map<String, Object> field = new LinkedHashMap<>();
    field.put("id", null);
    field.put("label", label);
    field.put("type", type);
    field.put("required", required);
    field.put("options", options);
    return field;
  }

  private static Map<String, Object> step(
      String kind, String employeeId, Map<String, Object> condition) {
    Map<String, Object> step = new LinkedHashMap<>();
    step.put("approverKind", kind);
    step.put("approverEmployeeId", employeeId);
    step.put("condition", condition);
    return step;
  }

  private List<String> names(HttpResponse<String> response) {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    List<String> names = new ArrayList<>();
    fx.read(response).forEach(t -> names.add(t.get("name").asString()));
    return names;
  }

  private static JsonNode find(JsonNode types, String name) {
    for (JsonNode type : types) {
      if (type.get("name").asString().equals(name)) {
        return type;
      }
    }
    throw new AssertionError("no type " + name);
  }

  private static JsonNode field(JsonNode type, String label) {
    for (JsonNode field : type.get("fields")) {
      if (field.get("label").asString().equals(label)) {
        return field;
      }
    }
    throw new AssertionError("no field " + label);
  }

  private static List<String> labels(JsonNode type) {
    List<String> labels = new ArrayList<>();
    type.get("fields").forEach(f -> labels.add(f.get("label").asString()));
    return labels;
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
