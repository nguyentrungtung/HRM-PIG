package vn.hrmpig.organization;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-28, US-29 (TASK-042): Group-wide internal directory and visual org chart. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class DirectoryAndOrgChartIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(990_000_000_000L);
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private ApiClient admin;

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    admin = fx.admin();
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void returnsOrgChartWithHeadAndActiveCounts() {
    String companyA = newCompany("DIRA");
    String branch = newUnit(companyA, "CN-HN", "Chi nhánh Hà Nội", "BRANCH", null);
    String dept = newUnit(companyA, "KD", "Phòng Kinh doanh", "DEPARTMENT", branch);
    final String emptyUnit = newUnit(companyA, "NS", "Phòng Nhân sự", "DEPARTMENT", null);

    String headId = createEmployee(companyA, branch, "Trần Trưởng Chi Nhánh", "Giám đốc chi nhánh");
    appointHead(companyA, branch, "CN-HN", "Chi nhánh Hà Nội", "BRANCH", null, headId);
    createEmployee(companyA, dept, "Nguyễn Nhân Viên 1", "Chuyên viên");
    createEmployee(companyA, dept, "Lê Nhân Viên 2", "Chuyên viên");
    // Future hire should NOT be counted in active org chart counts
    createEmployee(
        companyA,
        dept,
        "Phạm Tương Lai",
        "Thực tập sinh",
        LocalDate.now(VN_ZONE).plusDays(5),
        null);

    HttpResponse<String> response = admin.get("/api/v1/org-chart?companyId=" + companyA);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    JsonNode body = json.readTree(response.body());

    assertThat(body.get("companies")).hasSize(1);
    assertThat(body.get("companies").get(0).get("employeeCount").asLong()).isEqualTo(3L);

    Map<String, JsonNode> units = unitsById(body.get("units"));
    assertThat(units.get(branch).get("headName").asString()).isEqualTo("Trần Trưởng Chi Nhánh");
    assertThat(units.get(branch).get("directEmployeeCount").asLong()).isEqualTo(1L);
    assertThat(units.get(branch).get("totalEmployeeCount").asLong()).isEqualTo(3L);

    assertThat(units.get(dept).get("directEmployeeCount").asLong()).isEqualTo(2L);
    assertThat(units.get(dept).get("totalEmployeeCount").asLong()).isEqualTo(2L);

    assertThat(units.get(emptyUnit).get("directEmployeeCount").asLong()).isZero();
    assertThat(units.get(emptyUnit).get("totalEmployeeCount").asLong()).isZero();
  }

  @Test
  void treatsMissingOrTerminatedHeadAsUnassigned() {
    String companyA = newCompany("DIRA");
    final String noHeadUnit =
        newUnit(companyA, "NOHEAD", "Đơn vị chưa có trưởng", "DEPARTMENT", null);
    String termHeadUnit = newUnit(companyA, "TERM", "Đơn vị trưởng đã nghỉ", "DEPARTMENT", null);
    String futureHeadUnit =
        newUnit(companyA, "FUT", "Đơn vị trưởng chưa vào làm", "DEPARTMENT", null);

    String termHeadId = createEmployee(companyA, termHeadUnit, "Vũ Đã Nghỉ", "Trưởng phòng");
    appointHead(
        companyA, termHeadUnit, "TERM", "Đơn vị trưởng đã nghỉ", "DEPARTMENT", null, termHeadId);
    terminateEmployee(termHeadId);

    String futureHeadId =
        createEmployee(
            companyA,
            futureHeadUnit,
            "Đặng Sắp Vào",
            "Trưởng phòng",
            LocalDate.now(VN_ZONE).plusDays(3),
            null);
    appointHead(
        companyA,
        futureHeadUnit,
        "FUT",
        "Đơn vị trưởng chưa vào làm",
        "DEPARTMENT",
        null,
        futureHeadId);

    HttpResponse<String> response = admin.get("/api/v1/org-chart?companyId=" + companyA);
    assertThat(response.statusCode()).isEqualTo(200);
    Map<String, JsonNode> units = unitsById(json.readTree(response.body()).get("units"));

    assertThat(units.get(noHeadUnit).get("headName").isNull()).isTrue();
    assertThat(units.get(termHeadUnit).get("headName").isNull()).isTrue();
    assertThat(units.get(futureHeadUnit).get("headName").isNull()).isTrue();
  }

  @Test
  void rejectsInvalidFilterUuid() {
    HttpResponse<String> orgBad = admin.get("/api/v1/org-chart?companyId=bad");
    assertThat(orgBad.statusCode()).isEqualTo(400);
  }

  private String newCompany(String prefixTag) {
    long n = SEQ.incrementAndGet() % 100000;
    return fx.newCompany(prefixTag + n);
  }

  private String newUnit(String companyId, String code, String name, String type, String parentId) {
    String body =
        json.writeValueAsString(
            Map.of(
                    "code",
                    code + "-" + (SEQ.incrementAndGet() % 10000),
                    "name",
                    name,
                    "type",
                    type,
                    "parentId",
                    parentId == null ? "" : parentId)
                .entrySet()
                .stream()
                .collect(
                    LinkedHashMap::new,
                    (m, e) ->
                        m.put(
                            e.getKey(),
                            "parentId".equals(e.getKey()) && parentId == null
                                ? null
                                : e.getValue()),
                    Map::putAll));
    HttpResponse<String> res = admin.post("/api/v1/companies/" + companyId + "/units", body);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return json.readTree(res.body()).get("id").asString();
  }

  private void appointHead(
      String companyId,
      String unitId,
      String code,
      String name,
      String type,
      String parentId,
      String headId) {
    JsonNode current = json.readTree(admin.get("/api/v1/companies/" + companyId + "/units").body());
    long version = 0;
    String actualCode = code;
    for (JsonNode u : current) {
      if (u.get("id").asString().equals(unitId)) {
        version = u.get("version").asLong();
        actualCode = u.get("code").asString();
      }
    }
    Map<String, Object> req = new LinkedHashMap<>();
    req.put("code", actualCode);
    req.put("name", name);
    req.put("type", type);
    req.put("parentId", parentId);
    req.put("headEmployeeId", headId);
    req.put("version", version);
    HttpResponse<String> updated =
        admin.put("/api/v1/units/" + unitId, json.writeValueAsString(req));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
  }

  private String createEmployee(String companyId, String unitId, String fullName, String jobTitle) {
    return createEmployee(companyId, unitId, fullName, jobTitle, LocalDate.of(2024, 1, 2), null);
  }

  private String createEmployee(
      String companyId,
      String unitId,
      String fullName,
      String jobTitle,
      LocalDate hireDate,
      String email) {
    long seq = SEQ.incrementAndGet();
    Map<String, Object> req = new LinkedHashMap<>();
    req.put("companyId", companyId);
    req.put("unitId", unitId);
    req.put("fullName", fullName);
    req.put("dateOfBirth", "1992-05-10");
    req.put("gender", "MALE");
    req.put("nationalId", "%012d".formatted(seq));
    req.put("phone", "09%08d".formatted(seq % 100_000_000L));
    req.put("email", email != null ? email : "dir" + seq + "@example.com");
    req.put("hireDate", hireDate.toString());
    req.put("jobTitle", jobTitle);
    req.put("address", "Số 123 Đường Nhạy Cảm, Hà Nội");
    req.put("taxCode", "8" + "%09d".formatted(seq % 1_000_000_000L));
    req.put("socialInsuranceNo", "%010d".formatted(seq % 10_000_000_000L));
    req.put("bankAccount", "1900" + "%08d".formatted(seq % 100_000_000L));
    req.put("bankName", "Vietcombank");
    HttpResponse<String> created = admin.post("/api/v1/employees", json.writeValueAsString(req));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private void terminateEmployee(String employeeId) {
    HttpResponse<String> leaving =
        admin.put(
            "/api/v1/employees/" + employeeId + "/leaving",
            "{\"lastDay\":\"2024-02-01\",\"reason\":\"Nghỉ việc\"}");
    assertThat(leaving.statusCode()).as(leaving.body()).isEqualTo(204);
    new org.springframework.jdbc.core.JdbcTemplate(
            new org.springframework.jdbc.datasource.DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()))
        .update("update emp_employee set status = 'TERMINATED' where id = ?::uuid", employeeId);
  }

  private static Map<String, JsonNode> unitsById(JsonNode array) {
    Map<String, JsonNode> map = new LinkedHashMap<>();
    for (JsonNode n : array) {
      map.put(n.get("id").asString(), n);
    }
    return map;
  }
}
