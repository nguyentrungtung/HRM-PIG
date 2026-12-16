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
    HttpResponse<String> dirCompanyBad = admin.get("/api/v1/directory?companyId=bad");
    HttpResponse<String> dirUnitBad = admin.get("/api/v1/directory?unitId=bad");
    assertThat(orgBad.statusCode()).isEqualTo(400);
    assertThat(dirCompanyBad.statusCode()).isEqualTo(400);
    assertThat(dirUnitBad.statusCode()).isEqualTo(400);
  }

  @Test
  void searchesActiveColleaguesAndHidesSensitiveFields() {
    String companyA = newCompany("DIRA");
    String unit = newUnit(companyA, "KD", "Phòng Kinh doanh", "DEPARTMENT", null);
    String empId =
        createEmployee(
            companyA,
            unit,
            "Nguyễn Văn A",
            "Chuyên viên kinh doanh",
            LocalDate.of(2024, 1, 2),
            "vana-" + SEQ.incrementAndGet() + "@example.com");
    // Employee has a future leaving_on: must still appear, and leavingOn must NOT be exposed
    HttpResponse<String> leaving =
        admin.put(
            "/api/v1/employees/" + empId + "/leaving",
            "{\"lastDay\":\""
                + LocalDate.now(VN_ZONE).plusDays(10)
                + "\",\"reason\":\"Chuyển công tác\"}");
    assertThat(leaving.statusCode()).as(leaving.body()).isEqualTo(204);

    HttpResponse<String> res =
        admin.get("/api/v1/directory?companyId=" + companyA + "&q=V%C4%83n%20A");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode body = json.readTree(res.body());
    assertThat(body.get("content")).hasSize(1);
    JsonNode entry = body.get("content").get(0);
    assertThat(entry.get("id").asString()).isEqualTo(empId);
    assertThat(entry.get("fullName").asString()).isEqualTo("Nguyễn Văn A");
    assertThat(entry.get("jobTitle").asString()).isEqualTo("Chuyên viên kinh doanh");
    assertThat(entry.get("unitName").asString()).isEqualTo("Phòng Kinh doanh");
    assertThat(entry.get("companyId").asString()).isEqualTo(companyA);
    assertThat(entry.get("companyName").asString()).startsWith("Công ty DIRA");
    assertThat(entry.get("email").asString()).startsWith("vana-");
    assertThat(entry.get("phone").asString()).startsWith("09");

    // Negative check (AC28.2): zero sensitive fields
    for (String forbidden :
        new String[] {
          "leavingOn",
          "leavingReason",
          "nationalId",
          "address",
          "dateOfBirth",
          "bankAccount",
          "bankName",
          "taxCode",
          "socialInsuranceNo",
          "salary",
          "emergencyContact",
          "dependents",
          "education"
        }) {
      assertThat(entry.has(forbidden)).as("must not expose " + forbidden).isFalse();
    }
  }

  @Test
  void excludesTerminatedEmployeesFromDirectoryAndCounts() {
    String companyA = newCompany("DIRA");
    String unit = newUnit(companyA, "KT", "Phòng Kế toán", "DEPARTMENT", null);
    final String activeId = createEmployee(companyA, unit, "Trần Đang Làm", "Kế toán viên");
    String terminatedId = createEmployee(companyA, unit, "Phạm Đã Nghỉ Việc", "Kế toán trưởng");
    terminateEmployee(terminatedId);

    HttpResponse<String> dirRes = admin.get("/api/v1/directory?companyId=" + companyA);
    assertThat(dirRes.statusCode()).isEqualTo(200);
    JsonNode content = json.readTree(dirRes.body()).get("content");
    assertThat(content).hasSize(1);
    assertThat(content.get(0).get("id").asString()).isEqualTo(activeId);

    HttpResponse<String> orgRes = admin.get("/api/v1/org-chart?companyId=" + companyA);
    assertThat(orgRes.statusCode()).isEqualTo(200);
    assertThat(json.readTree(orgRes.body()).get("companies").get(0).get("employeeCount").asLong())
        .isEqualTo(1L);
  }

  @Test
  void allowsAnyAuthenticatedUserAcrossGroupAndRejectsAnonymous() {
    String companyA = newCompany("DIRA");
    String companyB = newCompany("DIRB");
    String unitA = newUnit(companyA, "UA", "Phòng A", "DEPARTMENT", null);
    String unitB = newUnit(companyB, "UB", "Phòng B", "DEPARTMENT", null);
    String emailA = "empa-" + SEQ.incrementAndGet() + "@example.com";
    createEmployee(
        companyA, unitA, "Nhân Viên Công Ty A", "Nhân viên", LocalDate.of(2024, 1, 2), emailA);
    String colleagueB = createEmployee(companyB, unitB, "Đồng Nghiệp Công Ty B", "Trưởng phòng B");
    appointHead(companyB, unitB, "UB", "Phòng B", "DEPARTMENT", null, colleagueB);

    // Employee scoped only to company A (Nhân viên = SELF role)
    String accountA = fx.accountWithRole(companyA, "Nhân viên");
    // Link account email or any plain authenticated account in company A
    ApiClient userA = fx.login(accountA);

    HttpResponse<String> dir = userA.get("/api/v1/directory?companyId=" + companyB);
    assertThat(dir.statusCode()).as(dir.body()).isEqualTo(200);
    JsonNode dirBody = json.readTree(dir.body());
    assertThat(dirBody.get("content")).hasSize(1);
    assertThat(dirBody.get("content").get(0).get("id").asString()).isEqualTo(colleagueB);
    assertThat(dirBody.get("content").get(0).has("nationalId")).isFalse();
    assertThat(dirBody.get("content").get(0).has("leavingOn")).isFalse();

    HttpResponse<String> chart = userA.get("/api/v1/org-chart");
    assertThat(chart.statusCode()).as(chart.body()).isEqualTo(200);
    JsonNode chartBody = json.readTree(chart.body());
    assertThat(chartBody.get("companies"))
        .anySatisfy(c -> assertThat(c.get("id").asString()).isEqualTo(companyA))
        .anySatisfy(c -> assertThat(c.get("id").asString()).isEqualTo(companyB));
    assertThat(chartBody.get("units"))
        .anySatisfy(u -> {
          assertThat(u.get("id").asString()).isEqualTo(unitB);
          assertThat(u.get("headName").asString()).isEqualTo("Đồng Nghiệp Công Ty B");
        });

    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/directory").statusCode()).isEqualTo(401);
      assertThat(anon.get("/api/v1/org-chart").statusCode()).isEqualTo(401);
    }
  }

  @Test
  void supportsUnaccentSearchConcurrentPostsAndExcludesFutureHires() {
    String companyA = newCompany("DIRA");
    String unitA = newUnit(companyA, "UA", "Phòng Kỹ thuật", "DEPARTMENT", null);
    String unitB = newUnit(companyA, "UB", "Phòng Vận hành", "DEPARTMENT", null);
    String subUnitB = newUnit(companyA, "UBS", "Tổ Bảo trì", "DEPARTMENT", unitB);

    String empA = createEmployee(companyA, unitA, "Lê Kiêm Nhiệm", "Kỹ sư");
    // Two concurrent posts inside unitB subtree -> must appear only ONCE when paging unitB!
    addConcurrentPost(empA, unitB, "Phó phòng vận hành");
    addConcurrentPost(empA, subUnitB, "Tổ trưởng bảo trì");

    String futureC =
        createEmployee(
            companyA,
            unitB,
            "Hoàng Chưa Vào Làm",
            "Nhân viên",
            LocalDate.now(VN_ZONE).plusDays(5),
            null);
    String empD = createEmployee(companyA, unitA, "Nguyễn Văn Ánh", "Chuyên viên");
    String empD2 = createEmployee(companyA, unitA, "Đặng Thị Đào", "Nhân viên");

    // Accent-insensitive Vietnamese search ("van anh" -> "Nguyễn Văn Ánh", "dang thi dao" -> "Đặng
    // Thị Đào")
    HttpResponse<String> unaccentSearch =
        admin.get("/api/v1/directory?companyId=" + companyA + "&q=van%20anh");
    assertThat(unaccentSearch.statusCode()).isEqualTo(200);
    assertThat(json.readTree(unaccentSearch.body()).get("content"))
        .singleElement()
        .satisfies(e -> assertThat(e.get("id").asString()).isEqualTo(empD));

    HttpResponse<String> strokeSearch =
        admin.get("/api/v1/directory?companyId=" + companyA + "&q=dang%20thi%20dao");
    assertThat(strokeSearch.statusCode()).isEqualTo(200);
    assertThat(json.readTree(strokeSearch.body()).get("content"))
        .singleElement()
        .satisfies(e -> assertThat(e.get("id").asString()).isEqualTo(empD2));

    // Unit-name unaccent search ("van hanh" matches empA via concurrent unitB!)
    HttpResponse<String> unitNameSearch =
        admin.get("/api/v1/directory?companyId=" + companyA + "&q=van%20hanh");
    assertThat(unitNameSearch.statusCode()).isEqualTo(200);
    assertThat(json.readTree(unitNameSearch.body()).get("content"))
        .singleElement()
        .satisfies(e -> assertThat(e.get("id").asString()).isEqualTo(empA));

    // Filter by unitB includes empA (with concurrentPosts) once, excludes futureC
    HttpResponse<String> byUnitB =
        admin.get("/api/v1/directory?companyId=" + companyA + "&unitId=" + unitB);
    assertThat(byUnitB.statusCode()).isEqualTo(200);
    JsonNode unitEntries = json.readTree(byUnitB.body()).get("content");
    assertThat(unitEntries).hasSize(1);
    assertThat(unitEntries.get(0).get("id").asString()).isEqualTo(empA);
    assertThat(unitEntries.get(0).get("concurrentPosts")).hasSize(2);
    assertThat(byUnitB.body()).doesNotContain(futureC);

    // Org chart counts empA ONLY in unitA (primary), 0 in unitB/subUnitB, excludes futureC
    HttpResponse<String> orgRes = admin.get("/api/v1/org-chart?companyId=" + companyA);
    assertThat(orgRes.statusCode()).isEqualTo(200);
    Map<String, JsonNode> units = unitsById(json.readTree(orgRes.body()).get("units"));
    assertThat(units.get(unitA).get("directEmployeeCount").asLong()).isEqualTo(3L);
    assertThat(units.get(unitB).get("directEmployeeCount").asLong()).isZero();
    assertThat(units.get(subUnitB).get("directEmployeeCount").asLong()).isZero();
  }

  private void addConcurrentPost(String employeeId, String unitId, String jobTitle) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("unitId", unitId);
    body.put("jobTitle", jobTitle);
    body.put("startDate", LocalDate.now(VN_ZONE).minusDays(1).toString());
    HttpResponse<String> res =
        admin.post(
            "/api/v1/employees/" + employeeId + "/concurrent-posts", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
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
