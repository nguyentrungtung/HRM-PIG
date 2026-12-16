package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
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
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.PseudonymizationScheduler;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * US-52 / AC2 / AC3 / BR-43 / SEC-18 (TASK-073): re-identification access control, 5-minute TTL,
 * Cache-Control: no-store, audit log with reason, and strict separation from SYSTEM_ADMIN.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class ReidentificationIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(913_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private PseudonymizationScheduler scheduler;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyA;
  private String unitA;
  private String companyB;
  private String unitB;
  private String dataAdminEmailA;
  private ApiClient dataAdminA;
  private String empA;
  private String psnA;
  private String psnB;
  private String dataAdminRoleIdA;

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    owner = HrFixture.owner();
    companyA = fx.newCompany("RA" + HrFixture.suffix().substring(0, 6));
    unitA = fx.newUnit(companyA, "UA" + HrFixture.suffix(), "Phòng A");
    companyB = fx.newCompany("RB" + HrFixture.suffix().substring(0, 6));
    unitB = fx.newUnit(companyB, "UB" + HrFixture.suffix(), "Phòng B");

    dataAdminRoleIdA = createDataAdminRole(companyA, "Quản trị dữ liệu");
    dataAdminEmailA = fx.accountWithEmail("reid-da-" + SEQ.incrementAndGet() + "@example.com");
    assignRole(dataAdminEmailA, companyA, dataAdminRoleIdA);
    dataAdminA = fx.login(dataAdminEmailA);

    empA =
        createPseudonymizedEmployee(
            companyA,
            unitA,
            "Nguyễn Văn X",
            "001203004567",
            "0912345678",
            "reid-x-" + SEQ.incrementAndGet() + "@example.com");
    psnA = pseudonymOf(empA);

    String empB =
        createPseudonymizedEmployee(
            companyB,
            unitB,
            "Trần Thị B",
            "001203009999",
            "0988887777",
            "reid-b-" + SEQ.incrementAndGet() + "@example.com");
    psnB = pseudonymOf(empB);
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void reidentifiesWithDataAdminRoleAndWritesAuditLog() {
    HttpResponse<String> response =
        dataAdminA.post(
            "/api/v1/employees/reidentify",
            fx.write(Map.of("pseudonym", psnA, "reason", "Toà án yêu cầu cung cấp")));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    assertThat(response.headers().firstValue("Cache-Control"))
        .isPresent()
        .get()
        .asString()
        .contains("no-store");

    JsonNode body = fx.read(response);
    assertThat(body.get("employeeId").asString()).isEqualTo(empA);
    assertThat(body.get("pseudonym").asString()).isEqualTo(psnA);
    assertThat(body.get("fullName").asString()).isEqualTo("Nguyễn Văn X");
    assertThat(body.get("dateOfBirth").asString()).isEqualTo("1988-05-15");
    assertThat(body.get("nationalId").asString()).isEqualTo("001203004567");
    assertThat(body.get("phone").asString()).isEqualTo("0912345678");
    assertThat(body.get("taxCode").asString()).isEqualTo("8001234567");
    assertThat(body.get("socialInsuranceNo").asString()).isEqualTo("7912345678");
    assertThat(body.get("bankAccount").asString()).isEqualTo("1903123456789");
    assertThat(body.get("ttlSeconds").asInt()).isEqualTo(300);
    assertThat(body.get("expiresAt").isNull()).isFalse();

    Map<String, Object> auditRow =
        owner.queryForMap(
            "select action, entity_type, actor_email, ip_address, array_to_string(fields, '|') as"
                + " fields from audit_log where entity_id = ?::uuid and action = 'VIEW_SENSITIVE'"
                + " order by occurred_at desc limit 1",
            empA);
    assertThat(auditRow.get("entity_type")).isEqualTo("EMPLOYEE");
    assertThat(auditRow.get("actor_email")).isEqualTo(dataAdminEmailA);
    assertThat(auditRow.get("ip_address")).isNotNull();
    assertThat((String) auditRow.get("fields"))
        .contains("REIDENTIFY")
        .contains("pseudonym=" + psnA)
        .contains("reason=Toà án yêu cầu cung cấp");
  }

  @Test
  void validatesReasonLengthAndBlocksCrossTenantLookup() {
    // Unauthenticated -> 401
    try (ApiClient anon = new ApiClient(port)) {
      anon.get("/api/v1/auth/csrf");
      assertThat(
              anon.post(
                      "/api/v1/employees/reidentify",
                      fx.write(Map.of("pseudonym", psnA, "reason", "Toà án yêu cầu cung cấp")))
                  .statusCode())
          .isEqualTo(401);
    }

    // Short / whitespace reason or blank pseudonym -> 400
    assertThat(
            dataAdminA
                .post(
                    "/api/v1/employees/reidentify",
                    fx.write(Map.of("pseudonym", psnA, "reason", "123456789")))
                .statusCode())
        .isEqualTo(400);
    assertThat(
            dataAdminA
                .post(
                    "/api/v1/employees/reidentify",
                    fx.write(Map.of("pseudonym", psnA, "reason", "         ")))
                .statusCode())
        .isEqualTo(400);
    assertThat(
            dataAdminA
                .post(
                    "/api/v1/employees/reidentify",
                    fx.write(Map.of("pseudonym", psnA, "reason", "  ngắn   ")))
                .statusCode())
        .isEqualTo(400);
    assertThat(
            dataAdminA
                .post(
                    "/api/v1/employees/reidentify",
                    fx.write(Map.of("pseudonym", "", "reason", "Toà án yêu cầu cung cấp")))
                .statusCode())
        .isEqualTo(400);

    // Unknown PSN -> 404
    assertThat(
            dataAdminA
                .post(
                    "/api/v1/employees/reidentify",
                    fx.write(Map.of("pseudonym", "PSN-000000000000", "reason", "Toà án yêu cầu")))
                .statusCode())
        .isEqualTo(404);

    // Cross-tenant PSN from company B -> 404 (RLS blocks)
    HttpResponse<String> crossTenant =
        dataAdminA.post(
            "/api/v1/employees/reidentify",
            fx.write(Map.of("pseudonym", psnB, "reason", "Toà án yêu cầu cung cấp")));
    assertThat(crossTenant.statusCode()).isEqualTo(404);
    assertThat(crossTenant.body()).doesNotContain("Trần Thị B");
  }

  @Test
  void rejectsSystemAdminAndBlocksMixedRoleAssignment() {
    String payload = fx.write(Map.of("pseudonym", psnA, "reason", "Toà án yêu cầu cung cấp"));

    // AC3: SYSTEM_ADMIN is denied 403
    assertThat(fx.admin().post("/api/v1/employees/reidentify", payload).statusCode())
        .isEqualTo(403);

    // HR and company ADMIN template roles do not have PRIVACY:VIEW -> 403
    ApiClient hr = fx.userWithRole(companyA, "HR");
    ApiClient companyAdmin = fx.userWithRole(companyA, "Quản trị");
    assertThat(hr.post("/api/v1/employees/reidentify", payload).statusCode()).isEqualTo(403);
    assertThat(companyAdmin.post("/api/v1/employees/reidentify", payload).statusCode())
        .isEqualTo(403);

    // Cannot assign role with PRIVACY:VIEW to a SYSTEM_ADMIN account -> 403
    // IDENTITY_PRIVILEGE_ESCALATION
    String sysAdminEmail =
        owner.queryForObject(
            "select email from iam_account where system_admin = true order by created_at desc limit"
                + " 1",
            String.class);
    String sysAdminId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, sysAdminEmail);

    HttpResponse<String> assignMixed =
        fx.admin()
            .put(
                "/api/v1/accounts/" + sysAdminId + "/companies/" + companyA + "/role",
                fx.write(Map.of("roleId", dataAdminRoleIdA)));
    assertThat(assignMixed.statusCode()).isEqualTo(403);
    assertThat(assignMixed.body()).contains("IDENTITY_PRIVILEGE_ESCALATION");

    // Cannot add PRIVACY:VIEW to a role currently held by a SYSTEM_ADMIN -> 403
    // IDENTITY_PRIVILEGE_ESCALATION
    String plainRoleId = createRole(companyA, "Nhóm hệ thống", List.of("EMPLOYEES:VIEW"));
    assertThat(
            fx.admin()
                .put(
                    "/api/v1/accounts/" + sysAdminId + "/companies/" + companyA + "/role",
                    fx.write(Map.of("roleId", plainRoleId)))
                .statusCode())
        .isEqualTo(200);

    HttpResponse<String> escalateRole =
        fx.admin()
            .put(
                "/api/v1/roles/" + plainRoleId,
                fx.write(
                    Map.of(
                        "name",
                        "Nhóm hệ thống",
                        "scope",
                        "COMPANY",
                        "viewSensitive",
                        false,
                        "version",
                        0L,
                        "permissions",
                        List.of(
                            Map.of("feature", "EMPLOYEES", "action", "VIEW"),
                            Map.of("feature", "PRIVACY", "action", "VIEW")))));
    assertThat(escalateRole.statusCode()).isEqualTo(403);
    assertThat(escalateRole.body()).contains("IDENTITY_PRIVILEGE_ESCALATION");
  }

  private String createDataAdminRole(String companyId, String name) {
    return createRole(companyId, name, List.of("PRIVACY:VIEW", "EMPLOYEES:VIEW"));
  }

  private String createRole(String companyId, String name, List<String> perms) {
    List<Map<String, String>> permDtos =
        perms.stream()
            .map(p -> {
              String[] parts = p.split(":");
              return Map.of("feature", parts[0], "action", parts[1]);
            })
            .toList();
    HttpResponse<String> created =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                fx.write(
                    Map.of(
                        "name",
                        name,
                        "scope",
                        "COMPANY",
                        "viewSensitive",
                        false,
                        "permissions",
                        permDtos)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private void assignRole(String email, String companyId, String roleId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
            + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        roleId,
        email);
  }

  private String createPseudonymizedEmployee(
      String companyId,
      String unitId,
      String fullName,
      String nationalId,
      String phone,
      String email) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1988-05-15");
    body.put("gender", "MALE");
    body.put("nationalId", nationalId);
    body.put("phone", phone);
    body.put("email", email);
    body.put("hireDate", "2010-01-10");
    body.put("jobTitle", "Kỹ sư");
    body.put("taxCode", "8001234567");
    body.put("socialInsuranceNo", "7912345678");
    body.put("bankAccount", "1903123456789");
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String empId = fx.read(created).get("id").asString();
    owner.update(
        "update emp_employee set status = 'TERMINATED', leaving_on = date '2015-01-01',"
            + " leaving_reason = 'Nghỉ' where id = ?::uuid",
        empId);
    scheduler.pseudonymizeDue(LocalDate.of(2026, 3, 2));
    return empId;
  }

  private String pseudonymOf(String empId) {
    return owner.queryForObject(
        "select pseudonym from emp_employee where id = ?::uuid", String.class, empId);
  }
}
