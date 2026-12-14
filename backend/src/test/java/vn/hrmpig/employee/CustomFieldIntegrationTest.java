package vn.hrmpig.employee;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-03 (TASK-018 TC-01…TC-05): custom fields of employee records, per company. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class CustomFieldIntegrationTest extends IntegrationTestSupport {

  private static final String FIELDS = "/api/v1/employees/custom-fields";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  private HrFixture fx;
  private String company;
  private String unit;
  private String employee;
  private ApiClient hr;

  @BeforeEach
  void companyWithEmployee() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    company = fx.newCompany("C" + HrFixture.suffix().substring(0, 5));
    unit = fx.newUnit(company, "U" + HrFixture.suffix(), "Phòng");
    employee = fx.newEmployee(company, unit);
    hr = fx.userWithRole(company, "HR");
  }

  @AfterEach
  void close() {
    fx.close();
  }

  @Test
  void definesSelectFieldAndStoresValue() {
    HttpResponse<String> created =
        define(company, "Size áo", "SELECT", List.of("S", "M", "L"), false);

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String field = fx.read(created).get("id").asString();
    assertThat(names(company)).containsExactly("Size áo");

    HttpResponse<String> saved = saveValues(Map.of(field, "M"));

    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    assertThat(record().get("customValues").get(field).asString()).isEqualTo("M");
  }

  @Test
  void requiredAndTypedValuesAreChecked() {
    String size = id(define(company, "Size áo", "SELECT", List.of("S", "M", "L"), true));
    String shoe = id(define(company, "Cỡ giày", "NUMBER", List.of(), false));
    String since = id(define(company, "Ngày cấp thẻ", "DATE", List.of(), false));

    HttpResponse<String> missing = saveValues(Map.of());
    HttpResponse<String> wrong = saveValues(Map.of(size, "XL", shoe, "abc", since, "31/02/2024"));

    assertThat(missing.statusCode()).isEqualTo(422);
    assertThat(missing.body()).contains("EMPLOYEE_CUSTOM_VALUE");
    assertThat(errorFields(missing)).containsExactly("customValues." + size);
    assertThat(wrong.statusCode()).isEqualTo(422);
    assertThat(errorFields(wrong))
        .containsExactlyInAnyOrder(
            "customValues." + size, "customValues." + shoe, "customValues." + since);
    assertThat(saveValues(Map.of(size, "S", shoe, "41.5", since, "2024-02-29")).statusCode())
        .isEqualTo(200);
  }

  @Test
  void otherCompanyDoesNotSeeField() {
    String field = id(define(company, "Size áo", "SELECT", List.of("S", "M", "L"), true));
    String other = fx.newCompany("C" + HrFixture.suffix().substring(0, 5));
    String otherUnit = fx.newUnit(other, "U" + HrFixture.suffix(), "Phòng");
    String otherEmployee = fx.newEmployee(other, otherUnit);

    assertThat(names(other)).isEmpty();
    Map<String, Object> body = editable(otherEmployee);
    body.put("customValues", Map.of(field, "M"));
    HttpResponse<String> foreign =
        fx.admin().put("/api/v1/employees/" + otherEmployee, fx.write(body));

    assertThat(foreign.statusCode()).isEqualTo(422);
    assertThat(errorFields(foreign)).containsExactly("customValues." + field);
  }

  @Test
  void definitionRules() {
    JsonNode size = fx.read(define(company, "Size áo", "SELECT", List.of("S", "M"), false));
    String field = size.get("id").asString();
    assertThat(saveValues(Map.of(field, "M")).statusCode()).isEqualTo(200);

    final HttpResponse<String> duplicate = define(company, "SIZE ÁO", "TEXT", List.of(), false);
    Map<String, Object> retyped = definition(company, "Size áo", "TEXT", List.of(), false);
    retyped.put("version", size.get("version").asLong());
    final HttpResponse<String> typeChange = hr.put(FIELDS + "/" + field, fx.write(retyped));
    Map<String, Object> grown = definition(company, "Size", "SELECT", List.of("S", "M", "L"), true);
    grown.put("version", size.get("version").asLong());
    HttpResponse<String> renamed = hr.put(FIELDS + "/" + field, fx.write(grown));

    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(duplicate.body()).contains("EMPLOYEE_CUSTOM_FIELD_EXISTS");
    assertThat(typeChange.statusCode()).isEqualTo(422);
    assertThat(typeChange.body()).contains("EMPLOYEE_CUSTOM_FIELD");
    assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
    assertThat(names(company)).containsExactly("Size");

    assertThat(hr.delete(FIELDS + "/" + field).statusCode()).isEqualTo(204);
    assertThat(names(company)).isEmpty();
    assertThat(saveValues(Map.of()).statusCode())
        .as("hidden field is no longer required")
        .isEqualTo(200);
    assertThat(
            HrFixture.owner()
                .queryForObject(
                    "select custom_values from emp_employee where id = ?::uuid",
                    String.class,
                    employee))
        .as("hidden field keeps its value")
        .contains(field);

    for (int i = 0; i < 30; i++) {
      assertThat(define(company, "Trường " + i, "TEXT", List.of(), false).statusCode())
          .isEqualTo(201);
    }
    HttpResponse<String> tooMany = define(company, "Trường 31", "TEXT", List.of(), false);
    assertThat(tooMany.statusCode()).isEqualTo(422);
    assertThat(define(company, "Chọn", "SELECT", List.of(), false).statusCode()).isIn(400, 422);
  }

  @Test
  void needsUpdateRightToDefine() {
    define(company, "Size áo", "SELECT", List.of("S", "M"), false);
    ApiClient manager = fx.userWithRole(company, "Quản lý");

    HttpResponse<String> denied =
        manager.post(FIELDS, fx.write(definition(company, "Khác", "TEXT", List.of(), false)));
    HttpResponse<String> listed = manager.get(FIELDS + "?companyId=" + company);

    assertThat(denied.statusCode()).as(denied.body()).isEqualTo(403);
    assertThat(listed.statusCode()).isEqualTo(200);
  }

  // ---------------------------------------------------------------- helpers

  private HttpResponse<String> define(
      String companyId, String name, String type, List<String> options, boolean required) {
    return hr.post(FIELDS, fx.write(definition(companyId, name, type, options, required)));
  }

  private static Map<String, Object> definition(
      String companyId, String name, String type, List<String> options, boolean required) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("name", name);
    body.put("type", type);
    body.put("options", options);
    body.put("required", required);
    body.put("position", 0);
    return body;
  }

  private String id(HttpResponse<String> response) {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return fx.read(response).get("id").asString();
  }

  private List<String> names(String companyId) {
    HttpResponse<String> listed = fx.admin().get(FIELDS + "?companyId=" + companyId);
    assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
    List<String> names = new ArrayList<>();
    fx.read(listed).forEach(f -> names.add(f.get("name").asString()));
    return names;
  }

  private JsonNode record() {
    return fx.read(hr.get("/api/v1/employees/" + employee));
  }

  private HttpResponse<String> saveValues(Map<String, String> values) {
    Map<String, Object> body = editable(employee);
    body.put("customValues", values);
    return hr.put("/api/v1/employees/" + employee, fx.write(body));
  }

  /** The record's current editable body (unit, title and manager unchanged). */
  private Map<String, Object> editable(String employeeId) {
    JsonNode e = fx.read(fx.admin().get("/api/v1/employees/" + employeeId));
    Map<String, Object> body =
        HrFixture.profile(
            e.get("companyId").asString(),
            e.get("unitId").asString(),
            e.get("nationalId").asString(),
            e.get("email").asString());
    body.put("version", e.get("version").asLong());
    return body;
  }

  private List<String> errorFields(HttpResponse<String> response) {
    List<String> fields = new ArrayList<>();
    JsonNode errors = fx.read(response).get("errors");
    if (errors != null) {
      errors.forEach(e -> fields.add(e.get("field").asString()));
    }
    return fields;
  }
}
