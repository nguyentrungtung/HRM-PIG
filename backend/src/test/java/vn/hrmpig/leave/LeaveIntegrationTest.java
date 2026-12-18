package vn.hrmpig.leave;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.leave.internal.service.LeavePolicyService;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.cache.CacheNames;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-18 (TASK-032): leave policy, balances, manual adjustments, and workflow deduction. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class LeaveIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "leave-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(700_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private CacheManager cacheManager;
  @Autowired private LeavePolicyService leavePolicyService;
  @Autowired private CurrentTenant currentTenant;
  @MockitoBean private JavaMailSender mail;

  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private JdbcTemplate owner;

  @BeforeEach
  void setUp() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    admin = login(createAccount(true));
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void enforcesAndDeductsPolicyBalanceThroughWorkflowRequests() {
    int year = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).getYear();
    String company = createCompany();
    String unit = createUnit(company, "Phòng Kinh doanh", null);
    ApiClient hr = userWithRole(company, "HR", null);
    Person manager =
        createPerson(company, unit, "Trần Quản Lý", "Quản lý", null, year - 3 + "-01-05");
    Person veteran =
        createPerson(company, unit, "Lê Thâm Niên", "Nhân viên", manager.id(), year - 6 + "-01-10");
    final ApiClient managerClient = login(manager.email());
    final ApiClient veteranClient = login(veteran.email());

    // Configure policy: 12 base + 1 per 5 years, upfront (accrueMonthly=false), expiry 12/31
    JsonNode initial = read(hr.get("/api/v1/companies/" + company + "/leave-policy"));
    assertThat(initial.get("baseDays").asDouble()).isEqualTo(12.0);
    HttpResponse<String> savedPolicy =
        hr.put(
            "/api/v1/companies/" + company + "/leave-policy",
            write(
                Map.of(
                    "baseDays",
                    "12.0",
                    "seniorityBonusDays",
                    "1.0",
                    "seniorityStepYears",
                    5,
                    "accrueMonthly",
                    false,
                    "carryOverExpiryMonth",
                    12,
                    "carryOverExpiryDay",
                    31,
                    "version",
                    initial.get("version").asLong())));
    assertThat(savedPolicy.statusCode()).as(savedPolicy.body()).isEqualTo(200);

    // Seed 2.0 carry-over days for the veteran -> 13.0 entitled + 2.0 carry-over = 15.0 remaining
    seedCarryOver(company, veteran.id(), year, "2.0");
    JsonNode balances =
        read(hr.get("/api/v1/companies/" + company + "/leave-balances?year=" + year));
    JsonNode row = findBalance(balances, veteran.id());
    assertThat(row.get("annualQuota").asDouble()).isEqualTo(13.0);
    assertThat(row.get("entitled").asDouble()).isEqualTo(13.0);
    assertThat(row.get("carriedOver").asDouble()).isEqualTo(2.0);
    assertThat(row.get("remaining").asDouble()).isEqualTo(15.0);

    // Submitting 15.5 days fails with WORKFLOW_LEAVE_EXCEEDED and remaining = 15.0
    String annualTypeId = requestTypeId(hr, company, "Nghỉ phép năm");
    HttpResponse<String> over =
        veteranClient.post(
            "/api/v1/companies/" + company + "/requests",
            leaveRequestBody(hr, annualTypeId, year, "15.5"));
    assertThat(over.statusCode()).as(over.body()).isEqualTo(422);
    assertThat(read(over).get("code").asString()).isEqualTo("WORKFLOW_LEAVE_EXCEEDED");
    assertThat(read(over).get("remaining").asDouble()).isEqualTo(15.0);

    // Submitting and approving 2.5 days consumes the 2.0 carry-over first, then 0.5 current year
    HttpResponse<String> ok =
        veteranClient.post(
            "/api/v1/companies/" + company + "/requests",
            leaveRequestBody(hr, annualTypeId, year, "2.5"));
    assertThat(ok.statusCode()).as(ok.body()).isEqualTo(201);
    JsonNode req = read(ok);
    HttpResponse<String> approved =
        managerClient.post(
            "/api/v1/requests/" + req.get("id").asString() + "/approve",
            write(Map.of("version", req.get("version").asLong())));
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);

    JsonNode after =
        findBalance(
            read(hr.get("/api/v1/companies/" + company + "/leave-balances?year=" + year)),
            veteran.id());
    assertThat(after.get("used").asDouble()).isEqualTo(2.5);
    assertThat(after.get("remaining").asDouble()).isEqualTo(12.5);
  }

  @Test
  void rejectsAdjustmentWithoutReasonAndAppliesValidHalfDayAdjustment() {
    int year = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).getYear();
    String company = createCompany();
    String unit = createUnit(company, "Phòng Hành chính", null);
    ApiClient hr = userWithRole(company, "HR", null);
    Person emp = createPerson(company, unit, "Phạm Nhân Sự", "Nhân viên", null, "2024-01-02");
    String url = "/api/v1/companies/" + company + "/leave-balances/" + emp.id() + "/adjustments";

    // AC6: blank reason rejected with 400
    HttpResponse<String> noReason =
        hr.post(url, write(Map.of("year", year, "deltaDays", "1.0", "reason", "   ")));
    assertThat(noReason.statusCode()).as(noReason.body()).isEqualTo(400);

    // Invalid step (0.3) and zero rejected with 422
    HttpResponse<String> badStep =
        hr.post(url, write(Map.of("year", year, "deltaDays", "0.3", "reason", "Bù phép")));
    assertThat(badStep.statusCode()).as(badStep.body()).isEqualTo(422);
    assertThat(read(badStep).get("code").asString()).isEqualTo("LV_INVALID_HALF_DAY_STEP");

    // Valid +1.5 days adjustment
    HttpResponse<String> valid =
        hr.post(url, write(Map.of("year", year, "deltaDays", "1.5", "reason", "Thưởng dự án")));
    assertThat(valid.statusCode()).as(valid.body()).isEqualTo(201);
    JsonNode updated = read(valid);
    assertThat(updated.get("adjusted").asDouble()).isEqualTo(1.5);

    HttpResponse<String> history = hr.get(url + "?year=" + year);
    assertThat(history.statusCode()).isEqualTo(200);
    JsonNode items = read(history);
    assertThat(items.size()).isEqualTo(1);
    assertThat(items.get(0).get("reason").asString()).isEqualTo("Thưởng dự án");
  }

  @Test
  void enforcesCompanyScopeAndBlocksCrossCompanyLeak() {
    int year = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")).getYear();
    final String companyA = createCompany();
    final String companyB = createCompany();
    String unitA1 = createUnit(companyA, "Đơn vị A1", null);
    String unitA2 = createUnit(companyA, "Đơn vị A2", null);
    final ApiClient hrA = userWithRole(companyA, "HR", null);
    Person mgrA1 = createPerson(companyA, unitA1, "Quản lý A1", "Quản lý", null, "2023-01-02");
    Person empA1 =
        createPerson(companyA, unitA1, "Nhân viên A1", "Nhân viên", mgrA1.id(), "2024-01-02");
    createPerson(companyA, unitA2, "Nhân viên A2", "Nhân viên", null, "2024-01-02");
    ApiClient mgrClient = login(mgrA1.email());
    ApiClient empClient = login(empA1.email());

    // Employee cannot update policy or adjust balances (403)
    assertThat(
            empClient
                .put(
                    "/api/v1/companies/" + companyA + "/leave-policy",
                    write(
                        Map.of(
                            "baseDays", "12.0",
                            "seniorityBonusDays", "1.0",
                            "seniorityStepYears", 5,
                            "accrueMonthly", true,
                            "carryOverExpiryMonth", 3,
                            "carryOverExpiryDay", 31,
                            "version", 0)))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            empClient
                .post(
                    "/api/v1/companies/"
                        + companyA
                        + "/leave-balances/"
                        + empA1.id()
                        + "/adjustments",
                    write(Map.of("year", year, "deltaDays", "1.0", "reason", "Tự cộng")))
                .statusCode())
        .isEqualTo(403);

    // Default employee has no ATTENDANCE:VIEW -> 403; granting it dynamically enforces BR-21 SELF
    assertThat(
            empClient
                .get("/api/v1/companies/" + companyA + "/leave-balances?year=" + year)
                .statusCode())
        .isEqualTo(403);
    HttpResponse<String> granted =
        admin.put(
            "/api/v1/roles/" + roleId(companyA, "Nhân viên"),
            write(
                Map.of(
                    "name",
                    "Nhân viên",
                    "scope",
                    "SELF",
                    "viewSensitive",
                    false,
                    "permissions",
                    List.of(Map.of("feature", "ATTENDANCE", "action", "VIEW")),
                    "version",
                    0)));
    assertThat(granted.statusCode()).as(granted.body()).isEqualTo(200);

    // BR-21: Employee with ATTENDANCE:VIEW sees only own row (1); Manager Unit A1 (2); HR all (3)
    assertThat(
            read(empClient.get("/api/v1/companies/" + companyA + "/leave-balances?year=" + year))
                .get("totalElements")
                .asLong())
        .isEqualTo(1L);
    assertThat(
            read(mgrClient.get("/api/v1/companies/" + companyA + "/leave-balances?year=" + year))
                .get("totalElements")
                .asLong())
        .isEqualTo(2L);
    assertThat(
            read(hrA.get("/api/v1/companies/" + companyA + "/leave-balances?year=" + year))
                .get("totalElements")
                .asLong())
        .isEqualTo(3L);

    // Cross-company isolation: HR of Company A cannot read or write Company B
    assertThat(hrA.get("/api/v1/companies/" + companyB + "/leave-policy").statusCode())
        .isEqualTo(403);
    assertThat(
            hrA.get("/api/v1/companies/" + companyB + "/leave-balances?year=" + year).statusCode())
        .isEqualTo(403);
  }

  @Test
  void rejectsStalePolicyUpdateWith409() {
    String company = createCompany();
    ApiClient hr = userWithRole(company, "HR", null);
    Map<String, Object> body =
        Map.of(
            "baseDays", "14.0",
            "seniorityBonusDays", "1.0",
            "seniorityStepYears", 5,
            "accrueMonthly", true,
            "carryOverExpiryMonth", 3,
            "carryOverExpiryDay", 31,
            "version", 0);

    HttpResponse<String> first =
        hr.put("/api/v1/companies/" + company + "/leave-policy", write(body));
    HttpResponse<String> stale =
        hr.put("/api/v1/companies/" + company + "/leave-policy", write(body));

    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    assertThat(stale.statusCode()).as(stale.body()).isEqualTo(409);
  }

  @Test
  void cachesLeavePolicyAndEvictsOnUpdate() {
    String companyA = createCompany();
    String companyB = createCompany();
    ApiClient hrA = userWithRole(companyA, "HR", null);
    final ApiClient hrB = userWithRole(companyB, "HR", null);

    HttpResponse<String> initial = hrA.get("/api/v1/companies/" + companyA + "/leave-policy");
    assertThat(initial.statusCode()).isEqualTo(200);
    assertThat(read(initial).get("baseDays").asString()).isEqualTo("12.0");
    assertThat(cacheManager.getCache(CacheNames.LEAVE_TYPES).get(UUID.fromString(companyA)))
        .isNotNull();

    Map<String, Object> updatedBody =
        Map.of(
            "baseDays", "15.5",
            "seniorityBonusDays", "1.0",
            "seniorityStepYears", 5,
            "accrueMonthly", true,
            "carryOverExpiryMonth", 3,
            "carryOverExpiryDay", 31,
            "version", 0);
    HttpResponse<String> updated =
        hrA.put("/api/v1/companies/" + companyA + "/leave-policy", write(updatedBody));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);

    HttpResponse<String> afterUpdate = hrA.get("/api/v1/companies/" + companyA + "/leave-policy");
    assertThat(afterUpdate.statusCode()).isEqualTo(200);
    assertThat(read(afterUpdate).get("baseDays").asString()).isEqualTo("15.5");
    currentTenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () ->
            assertThat(leavePolicyService.specFor(UUID.fromString(companyA)).baseDays())
                .isEqualByComparingTo("15.5"));

    // Cross-company caller must remain denied even while companyA's policy is warm in Redis cache
    assertThat(hrB.get("/api/v1/companies/" + companyA + "/leave-policy").statusCode())
        .isEqualTo(403);
  }

  // --------------------------------------------------------------------------- helpers

  private record Person(String id, String email) {}

  private String createAccount(boolean sysAdmin) {
    String email = "lv-" + UUID.randomUUID() + "@hrm.local";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (sysAdmin) {
      account.grantSystemAdmin();
    }
    accounts.saveAndFlush(account);
    return email;
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private String createCompany() {
    String code = "L" + UUID.randomUUID().toString().replace("-", "").substring(0, 5).toUpperCase();
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            write(Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", code)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String createUnit(String companyId, String name, String parentId) {
    String code = "U" + UUID.randomUUID().toString().replace("-", "").substring(0, 5).toUpperCase();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    body.put("parentId", parentId);
    HttpResponse<String> res = admin.post("/api/v1/companies/" + companyId + "/units", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String roleId(String companyId, String name) {
    for (JsonNode r : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (r.get("name").asString().equals(name)) {
        return r.get("id").asString();
      }
    }
    throw new IllegalStateException("Role not found: " + name);
  }

  private void assignRole(String email, String companyId, String roleId, String unitId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
            + " ?::uuid, ?::uuid, now(), now(), 0 from iam_account a where a.email = ?",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        roleId,
        unitId,
        email);
  }

  private ApiClient userWithRole(String companyId, String role, String unitId) {
    String email = createAccount(false);
    assignRole(email, companyId, roleId(companyId, role), unitId);
    return login(email);
  }

  private Person createPerson(
      String companyId,
      String unitId,
      String fullName,
      String role,
      String managerId,
      String hireDate) {
    String email = createAccount(false);
    String scopedUnit = "Quản lý".equals(role) ? unitId : null;
    assignRole(email, companyId, roleId(companyId, role), scopedUnit);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1990-05-01");
    body.put("gender", "MALE");
    body.put("nationalId", "%012d".formatted(SEQ.incrementAndGet()));
    body.put("phone", "0912345678");
    body.put("email", email);
    body.put("hireDate", hireDate);
    body.put("jobTitle", role);
    body.put("managerId", managerId);
    HttpResponse<String> res = admin.post("/api/v1/employees", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return new Person(read(res).get("id").asString(), email);
  }

  private void seedCarryOver(String companyId, String employeeId, int year, String carriedOver) {
    Instant now = Instant.now();
    owner.update(
        "insert into lv_balance (id, group_id, company_id, employee_id, year, carried_over,"
            + " carried_over_used, adjusted, used, created_at, updated_at, version) values"
            + " (?::uuid, ?, ?::uuid, ?::uuid, ?, ?::numeric, 0, 0, 0, ?, ?, 0)",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        employeeId,
        year,
        carriedOver,
        java.sql.Timestamp.from(now),
        java.sql.Timestamp.from(now));
  }

  private JsonNode findBalance(JsonNode page, String employeeId) {
    for (JsonNode row : page.get("content")) {
      if (row.get("employeeId").asString().equals(employeeId)) {
        return row;
      }
    }
    throw new AssertionError("Balance row not found for " + employeeId);
  }

  private String requestTypeId(ApiClient client, String companyId, String name) {
    for (JsonNode t : read(client.get("/api/v1/companies/" + companyId + "/request-types"))) {
      if (t.get("name").asString().equals(name)) {
        return t.get("id").asString();
      }
    }
    throw new IllegalStateException("Request type not found: " + name);
  }

  private String leaveRequestBody(ApiClient client, String typeId, int year, String days) {
    JsonNode type = read(client.get("/api/v1/request-types/" + typeId));
    String periodId = null;
    String daysId = null;
    for (JsonNode f : type.get("fields")) {
      if ("Từ ngày – đến ngày".equals(f.get("label").asString())) {
        periodId = f.get("id").asString();
      } else if ("Số ngày nghỉ".equals(f.get("label").asString())) {
        daysId = f.get("id").asString();
      }
    }
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(periodId, "%d-03-02/%d-03-04".formatted(year, year));
    values.put(daysId, days);
    return write(Map.of("requestTypeId", typeId, "values", values));
  }

  private JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  private String write(Object value) {
    return json.writeValueAsString(value);
  }
}
