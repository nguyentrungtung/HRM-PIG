package vn.hrmpig.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.YearMonth;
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
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-20 (TASK-034): web punch (IP/GPS + branch inheritance), my-calendar, and security. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AttendancePunchIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "att-punch-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(960_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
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
  void webPunchWithinAllowedCidrAndGpsAndInheritanceAndMyCalendar() throws Exception {
    UUID companyId = createCompany("ATP1");
    UUID branchId = createUnit(companyId, "Chi nhánh Hà Nội", "BRANCH", null);
    UUID teamId = createUnit(companyId, "Phòng Kỹ thuật", "DEPARTMENT", branchId);

    String empEmail = "emp-" + UUID.randomUUID() + "@hrm.local";
    final UUID empAccountId = createAccount(false, empEmail);
    assignRole(companyId, empAccountId, "Nhân viên");
    UUID empId = createEmployee(companyId, teamId, empEmail, "CC-001");
    ApiClient employeeClient = login(empEmail);

    // Unconfigured branch -> rejected with 422 ATT_OUTSIDE_ALLOWED_AREA (TC-03)
    HttpResponse<String> unconfigured = employeeClient.post("/api/v1/attendance/punches", "{}");
    assertThat(unconfigured.statusCode()).isEqualTo(422);
    assertThat(json.readTree(unconfigured.body()).get("code").asString())
        .isEqualTo("ATT_OUTSIDE_ALLOWED_AREA");

    // Configure IP CIDR (localhost IPv4/IPv6) + GPS on parent branch (TC-01, TC-08)
    HttpResponse<String> putLoc =
        admin.put(
            "/api/v1/companies/" + companyId + "/attendance-locations/" + branchId,
            json.writeValueAsString(
                Map.of(
                    "allowedCidrs",
                    List.of("127.0.0.1/32", "::1/128"),
                    "latitude",
                    21.028511,
                    "longitude",
                    105.804817,
                    "radiusMeters",
                    150)));
    assertThat(putLoc.statusCode()).isEqualTo(200);

    // Child unit inherits parent branch location -> web punch succeeds
    HttpResponse<String> punch1 = employeeClient.post("/api/v1/attendance/punches", "{}");
    assertThat(punch1.statusCode()).isEqualTo(201);
    JsonNode punch1Json = json.readTree(punch1.body());
    assertThat(punch1Json.get("employeeId").asString()).isEqualTo(empId.toString());
    assertThat(punch1Json.get("source").asString()).isEqualTo("WEB");

    // Restrict branch CIDR to an unrelated IP, keep GPS -> GPS inside radius succeeds (TC-02)
    HttpResponse<String> putGpsOnly =
        admin.put(
            "/api/v1/companies/" + companyId + "/attendance-locations/" + branchId,
            json.writeValueAsString(
                Map.of(
                    "allowedCidrs",
                    List.of("198.51.100.10/32"),
                    "latitude",
                    21.028511,
                    "longitude",
                    105.804817,
                    "radiusMeters",
                    150,
                    "version",
                    0)));
    assertThat(putGpsOnly.statusCode()).isEqualTo(200);

    // Outside GPS radius -> rejected
    HttpResponse<String> outside =
        employeeClient.post(
            "/api/v1/attendance/punches",
            json.writeValueAsString(Map.of("latitude", 21.050000, "longitude", 105.804817)));
    assertThat(outside.statusCode()).isEqualTo(422);
    assertThat(json.readTree(outside.body()).get("code").asString())
        .isEqualTo("ATT_OUTSIDE_ALLOWED_AREA");

    // Inside GPS radius (after 1s so punched_at differs if needed) -> succeeds
    Thread.sleep(1100);
    HttpResponse<String> insideGps =
        employeeClient.post(
            "/api/v1/attendance/punches",
            json.writeValueAsString(Map.of("latitude", 21.028700, "longitude", 105.804900)));
    assertThat(insideGps.statusCode()).isEqualTo(201);

    // My calendar shows punches and workday (TC-04)
    String month = YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh")).toString();
    HttpResponse<String> cal = employeeClient.get("/api/v1/attendance/my-calendar?month=" + month);
    assertThat(cal.statusCode()).isEqualTo(200);
    JsonNode calJson = json.readTree(cal.body());
    assertThat(calJson.get("totalWorkdays").asInt()).isGreaterThanOrEqualTo(1);
    assertThat(empAccountId).isNotNull();
  }

  @Test
  void enforcesCompanyAuthorizationAndTenantIsolation() throws Exception {
    final UUID companyA = createCompany("ATP2A");
    UUID companyB = createCompany("ATP2B");
    UUID unitB = createUnit(companyB, "Branch B", "BRANCH", null);

    // Unauthenticated -> 401
    HttpResponse<String> anon = client().get("/api/v1/attendance/my-calendar");
    assertThat(anon.statusCode()).isEqualTo(401);

    // Regular employee without ATTENDANCE:UPDATE -> 403
    String empEmail = "user-" + UUID.randomUUID() + "@hrm.local";
    createAccount(false, empEmail);
    ApiClient userClient = login(empEmail);
    HttpResponse<String> forbidden =
        userClient.put(
            "/api/v1/companies/" + companyB + "/attendance-locations/" + unitB,
            json.writeValueAsString(Map.of("allowedCidrs", List.of("10.0.0.0/24"))));
    assertThat(forbidden.statusCode()).isEqualTo(403);

    // Admin can configure company A, cannot mix unit of company B into company A
    HttpResponse<String> cross =
        admin.put(
            "/api/v1/companies/" + companyA + "/attendance-locations/" + unitB,
            json.writeValueAsString(Map.of("allowedCidrs", List.of("10.0.0.0/24"))));
    assertThat(cross.statusCode()).isEqualTo(422);
  }

  private UUID createCompany(String prefix) throws Exception {
    String code = prefix + SEQ.incrementAndGet() % 10000;
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of(
                    "code", code,
                    "name", "Company " + code,
                    "employeeCodePrefix", code)));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createUnit(UUID companyId, String name, String type, UUID parentId)
      throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "U" + SEQ.incrementAndGet() % 100000);
    body.put("name", name);
    body.put("type", type);
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    HttpResponse<String> res =
        admin.post("/api/v1/companies/" + companyId + "/units", json.writeValueAsString(body));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createEmployee(UUID companyId, UUID unitId, String email, String attendanceCode)
      throws Exception {
    long n = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", "Nguyễn Văn Chấm Công");
    body.put("dateOfBirth", "1995-05-10");
    body.put("gender", "MALE");
    body.put("nationalId", String.format("%012d", n));
    body.put("phone", String.format("09%08d", n % 100_000_000L));
    body.put("email", email);
    body.put("hireDate", "2024-01-01");
    body.put("jobTitle", "Kỹ sư");
    body.put("attendanceCode", attendanceCode);
    HttpResponse<String> res = admin.post("/api/v1/employees", json.writeValueAsString(body));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asString());
  }

  private UUID createAccount(boolean sysAdmin) {
    return createAccount(sysAdmin, "att-admin-" + UUID.randomUUID() + "@hrm.local");
  }

  private UUID createAccount(boolean sysAdmin, String email) {
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (sysAdmin) {
      account.grantSystemAdmin();
    }
    Account saved = accounts.save(account);
    if (organization.groupId() == null) {
      owner.execute(
          "insert into org_group (id, code, name, created_at, updated_at)"
              + " values (gen_random_uuid(), 'DEFAULT', 'Default', now(), now())"
              + " on conflict do nothing");
    }
    return saved.getId();
  }

  private void assignRole(UUID companyId, UUID accountId, String roleName) throws Exception {
    HttpResponse<String> rolesRes = admin.get("/api/v1/companies/" + companyId + "/roles");
    assertThat(rolesRes.statusCode()).isEqualTo(200);
    UUID roleId = null;
    for (JsonNode r : json.readTree(rolesRes.body())) {
      if (roleName.equals(r.get("name").asString())) {
        roleId = UUID.fromString(r.get("id").asString());
        break;
      }
    }
    assertThat(roleId).isNotNull();
    HttpResponse<String> assignRes =
        admin.put(
            "/api/v1/accounts/" + accountId + "/companies/" + companyId + "/role",
            json.writeValueAsString(Map.of("roleId", roleId)));
    assertThat(assignRes.statusCode()).isIn(200, 204);
  }

  private ApiClient client() {
    ApiClient c = new ApiClient(port);
    clients.add(c);
    return c;
  }

  private ApiClient login(UUID accountId) {
    String email = accounts.findById(accountId).orElseThrow().getEmail();
    return login(email);
  }

  private ApiClient login(String email) {
    return client().login(email, PASSWORD);
  }
}
