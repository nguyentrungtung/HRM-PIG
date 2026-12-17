package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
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
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * Integration tests for employee salary profiles (TASK-075, US-33, BR-03): effective-dated lookup,
 * AES-256-GCM encryption at rest, SENSITIVE:VIEW & scope enforcement, cross-company RLS, and audit
 * logging without leaking sensitive values.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class EmployeeSalaryIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "salary-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(821_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private PayrollFacade payrollFacade;
  @Autowired private OrganizationFacade organization;
  @Autowired private CurrentTenant tenant;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private final List<ApiClient> clients = new ArrayList<>();
  private JdbcTemplate owner;
  private ApiClient admin;
  private String companyId;
  private String otherCompanyId;
  private String unitOneId;
  private String unitTwoId;
  private String empOneId;
  private String empTwoId;
  private ApiClient hr;
  private ApiClient otherHr;
  private ApiClient payrollNoSensitive;
  private ApiClient unitScopedSensitive;
  private ApiClient manager;

  @BeforeEach
  void setUp() throws Exception {
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));

    String adminEmail = "sal-admin-" + SEQ.incrementAndGet() + "@example.com";
    Account adminAcc =
        new Account(adminEmail, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    adminAcc.grantSystemAdmin();
    accounts.save(adminAcc);
    admin = track(new ApiClient(port).login(adminEmail, PASSWORD));

    companyId = createCompany();
    otherCompanyId = createCompany();
    unitOneId = createUnit(companyId, "U1", "Phòng A");
    unitTwoId = createUnit(companyId, "U2", "Phòng B");
    empOneId = createEmployee(companyId, unitOneId, "Nguyễn Văn X");
    empTwoId = createEmployee(companyId, unitTwoId, "Trần Thị Y");

    hr = track(new ApiClient(port).login(createStaffAccount(companyId, null, "HR"), PASSWORD));
    otherHr =
        track(new ApiClient(port).login(createStaffAccount(otherCompanyId, null, "HR"), PASSWORD));
    manager =
        track(
            new ApiClient(port)
                .login(createStaffAccount(companyId, unitOneId, "Quản lý"), PASSWORD));

    String noSensRoleId =
        createCustomRole(
            companyId,
            "Payroll No Sensitive " + SEQ.incrementAndGet(),
            "COMPANY",
            false,
            List.of("VIEW", "CREATE", "UPDATE", "DELETE"));
    payrollNoSensitive =
        track(
            new ApiClient(port)
                .login(createAccountWithRoleId(companyId, null, noSensRoleId), PASSWORD));

    String unitSensRoleId =
        createCustomRole(
            companyId,
            "Payroll Unit Sensitive " + SEQ.incrementAndGet(),
            "UNIT",
            true,
            List.of("VIEW", "CREATE", "UPDATE", "DELETE"));
    unitScopedSensitive =
        track(
            new ApiClient(port)
                .login(createAccountWithRoleId(companyId, unitOneId, unitSensRoleId), PASSWORD));
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void resolvesEffectiveSalaryByDateAndOrdersHistoryNewestFirst() throws Exception {
    HttpResponse<String> jan =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-01-01", 10_000_000L, 10_000_000L, 1_000_000L, 500_000L, 1, null));
    assertThat(jan.statusCode()).as(jan.body()).isEqualTo(201);

    HttpResponse<String> apr =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-04-01", 12_000_000L, 11_000_000L, 1_500_000L, 730_000L, 2, null));
    assertThat(apr.statusCode()).as(apr.body()).isEqualTo(201);

    HttpResponse<String> march = hr.get(salariesUrl(companyId, empOneId) + "?asOf=2026-03-31");
    assertThat(march.statusCode()).isEqualTo(200);
    JsonNode marchBody = json.readTree(march.body());
    assertThat(marchBody.get("effective").get("baseSalary").asLong()).isEqualTo(10_000_000L);
    assertThat(marchBody.get("history")).hasSize(2);
    assertThat(marchBody.get("history").get(0).get("effectiveFrom").asString())
        .isEqualTo("2026-04-01");
    assertThat(marchBody.get("history").get(1).get("effectiveFrom").asString())
        .isEqualTo("2026-01-01");

    HttpResponse<String> april = hr.get(salariesUrl(companyId, empOneId) + "?asOf=2026-04-30");
    assertThat(april.statusCode()).isEqualTo(200);
    JsonNode aprilBody = json.readTree(april.body());
    assertThat(aprilBody.get("effective").get("baseSalary").asLong()).isEqualTo(12_000_000L);
    assertThat(aprilBody.get("effective").get("insuranceSalary").asLong()).isEqualTo(11_000_000L);
    assertThat(aprilBody.get("effective").get("taxableAllowance").asLong()).isEqualTo(1_500_000L);
    assertThat(aprilBody.get("effective").get("nonTaxableAllowance").asLong()).isEqualTo(730_000L);
    assertThat(aprilBody.get("effective").get("dependentsCount").asInt()).isEqualTo(2);

    HttpResponse<String> before = hr.get(salariesUrl(companyId, empOneId) + "?asOf=2025-12-31");
    assertThat(before.statusCode()).isEqualTo(200);
    assertThat(json.readTree(before.body()).get("effective").isNull()).isTrue();

    // PayrollFacade.effectiveSalary returns effective salary for March (10M) & April (12M)
    UUID cid = UUID.fromString(companyId);
    UUID eid = UUID.fromString(empOneId);
    TenantContext ctx = new TenantContext(organization.groupId(), Set.of(cid), false);
    Optional<EffectiveEmployeeSalary> marFacade =
        tenant.callAs(
            ctx, () -> payrollFacade.effectiveSalary(cid, eid, LocalDate.of(2026, 3, 31)));
    assertThat(marFacade).isPresent();
    assertThat(marFacade.get().baseSalary()).isEqualTo(10_000_000L);
    Optional<EffectiveEmployeeSalary> aprFacade =
        tenant.callAs(
            ctx, () -> payrollFacade.effectiveSalary(cid, eid, LocalDate.of(2026, 4, 30)));
    assertThat(aprFacade).isPresent();
    assertThat(aprFacade.get().baseSalary()).isEqualTo(12_000_000L);

    // DryRunService resolves SALARY variables for authorized caller and hides them without
    // SENSITIVE:VIEW
    List<Map<String, Object>> draftItems =
        List.of(
            Map.of(
                "code",
                "tong_luong",
                "name",
                "Tổng lương",
                "kind",
                "TAXABLE_INCOME",
                "displayOrder",
                1,
                "expression",
                "luong_co_ban + phu_cap"));
    HttpResponse<String> dryApr =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            json.writeValueAsString(
                Map.of("employeeId", empOneId, "month", "2026-04", "items", draftItems)));
    assertThat(dryApr.statusCode()).as(dryApr.body()).isEqualTo(200);
    JsonNode dryAprNode = json.readTree(dryApr.body());
    assertThat(dryAprNode.get("items").get(0).get("amount").asLong()).isEqualTo(13_500_000L);
    assertThat(varSource(dryAprNode, "luong_co_ban")).isEqualTo("SALARY");

    HttpResponse<String> dryMar =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            json.writeValueAsString(
                Map.of("employeeId", empOneId, "month", "2026-03", "items", draftItems)));
    assertThat(dryMar.statusCode()).isEqualTo(200);
    assertThat(json.readTree(dryMar.body()).get("items").get(0).get("amount").asLong())
        .isEqualTo(11_000_000L);

    // Manual override wins over SALARY
    HttpResponse<String> dryOverride =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            json.writeValueAsString(
                Map.of(
                    "employeeId",
                    empOneId,
                    "month",
                    "2026-04",
                    "items",
                    draftItems,
                    "variableOverrides",
                    Map.of("luong_co_ban", 20_000_000L))));
    assertThat(dryOverride.statusCode()).isEqualTo(200);
    JsonNode dryOvNode = json.readTree(dryOverride.body());
    assertThat(dryOvNode.get("items").get(0).get("amount").asLong()).isEqualTo(21_500_000L);
    assertThat(varSource(dryOvNode, "luong_co_ban")).isEqualTo("MANUAL");

    // Caller with PAYROLL:VIEW but NO SENSITIVE:VIEW must NOT receive real salary from DB
    HttpResponse<String> dryNoSens =
        payrollNoSensitive.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            json.writeValueAsString(
                Map.of("employeeId", empOneId, "month", "2026-04", "items", draftItems)));
    assertThat(dryNoSens.statusCode()).isEqualTo(200);
    JsonNode dryNoSensNode = json.readTree(dryNoSens.body());
    assertThat(dryNoSensNode.get("items").get(0).get("amount").asLong()).isZero();
    assertThat(varSource(dryNoSensNode, "luong_co_ban")).isEqualTo("DEFAULT");
  }

  private static String varSource(JsonNode dryRun, String code) {
    for (JsonNode v : dryRun.get("resolvedVariables")) {
      if (code.equals(v.get("code").asString())) {
        return v.get("source").asString();
      }
    }
    throw new AssertionError("Variable not found: " + code);
  }

  @Test
  void crudEncryptsSensitiveColumnsAtRestAndEnforcesValidationAndConflicts() throws Exception {
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            json.writeValueAsString(
                Map.ofEntries(
                    Map.entry("effectiveFrom", "2026-02-01"),
                    Map.entry("baseSalary", 15_500_000L),
                    Map.entry("insuranceSalary", 12_000_000L),
                    Map.entry("taxableAllowance", 0L),
                    Map.entry("nonTaxableAllowance", 730_000L),
                    Map.entry("allowanceDetail", "Ăn trưa 730k"),
                    Map.entry("dependentsCount", 0),
                    Map.entry("bankAccount", "001122334455"),
                    Map.entry("bankName", "Vietcombank"),
                    Map.entry("bankBranch", "CN Hà Nội"),
                    Map.entry("note", "Hợp đồng mới"))));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode c = json.readTree(created.body());
    String salaryId = c.get("id").asString();
    final long version = c.get("version").asLong();

    // Verify ciphertext at rest in Postgres (no plaintext leak in bytea columns)
    Map<String, Object> raw =
        owner.queryForMap(
            "select base_salary, insurance_salary, taxable_allowance, non_taxable_allowance,"
                + " allowance_detail, bank_account from pay_employee_salary where id = ?::uuid",
            salaryId);
    assertEncrypted(raw.get("base_salary"), "15500000");
    assertEncrypted(raw.get("insurance_salary"), "12000000");
    assertEncrypted(raw.get("taxable_allowance"), "0");
    assertEncrypted(raw.get("non_taxable_allowance"), "730000");
    assertEncrypted(raw.get("allowance_detail"), "730k");
    assertEncrypted(raw.get("bank_account"), "001122334455");

    // Duplicate effectiveFrom returns 409 PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS
    HttpResponse<String> dup =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-02-01", 10_000_000L, 10_000_000L, 0L, 0L, 0, null));
    assertThat(dup.statusCode()).isEqualTo(409);
    assertThat(json.readTree(dup.body()).get("code").asString())
        .isEqualTo("PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS");

    // Negative salary rejected (422 / 400)
    HttpResponse<String> negative =
        hr.post(
            salariesUrl(companyId, empOneId), salaryBody("2026-03-01", -1L, 0L, 0L, 0L, 0, null));
    assertThat(negative.statusCode()).isIn(400, 422);

    // Zero VND & max 50 dependents boundary valid on PUT
    HttpResponse<String> updated =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + salaryId,
            salaryBody("2026-02-01", 0L, 0L, 0L, 0L, 50, version));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    JsonNode u = json.readTree(updated.body());
    assertThat(u.get("baseSalary").asLong()).isZero();
    assertThat(u.get("dependentsCount").asInt()).isEqualTo(50);

    // Stale version returns 409
    HttpResponse<String> stale =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + salaryId,
            salaryBody("2026-02-01", 1_000_000L, 0L, 0L, 0L, 0, version));
    assertThat(stale.statusCode()).isEqualTo(409);

    // Delete succeeds (204)
    HttpResponse<String> deleted = hr.delete(salariesUrl(companyId, empOneId) + "/" + salaryId);
    assertThat(deleted.statusCode()).isEqualTo(204);
    HttpResponse<String> afterDelete = hr.get(salariesUrl(companyId, empOneId));
    assertThat(json.readTree(afterDelete.body()).get("history")).isEmpty();
  }

  @Test
  void blocksCallersWithoutSensitiveViewOutOfScopeOrCrossCompany() throws Exception {
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-01-01", 10_000_000L, 10_000_000L, 0L, 0L, 0, null));
    assertThat(created.statusCode()).isEqualTo(201);
    String salaryId = json.readTree(created.body()).get("id").asString();
    long version = json.readTree(created.body()).get("version").asLong();

    // Built-in Manager (no PAYROLL, no SENSITIVE:VIEW) -> 403
    assertThat(manager.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(403);

    // Role with PAYROLL:* but viewSensitive=false -> 403 on ALL endpoints
    assertThat(payrollNoSensitive.get(salariesUrl(companyId, empOneId)).statusCode())
        .isEqualTo(403);
    assertThat(
            payrollNoSensitive
                .post(
                    salariesUrl(companyId, empOneId),
                    salaryBody("2026-05-01", 11_000_000L, 10_000_000L, 0L, 0L, 0, null))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            payrollNoSensitive
                .put(
                    salariesUrl(companyId, empOneId) + "/" + salaryId,
                    salaryBody("2026-01-01", 11_000_000L, 10_000_000L, 0L, 0L, 0, version))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            payrollNoSensitive
                .delete(salariesUrl(companyId, empOneId) + "/" + salaryId)
                .statusCode())
        .isEqualTo(403);

    // Unit-scoped role with SENSITIVE:VIEW can read unitA, blocked (403) on unitB
    assertThat(unitScopedSensitive.get(salariesUrl(companyId, empOneId)).statusCode())
        .isEqualTo(200);
    HttpResponse<String> outOfScope = unitScopedSensitive.get(salariesUrl(companyId, empTwoId));
    assertThat(outOfScope.statusCode()).isEqualTo(403);
    assertThat(json.readTree(outOfScope.body()).get("code").asString())
        .isEqualTo("PAYROLL_EMPLOYEE_OUT_OF_SCOPE");

    // Cross-company HR cannot access Company A employee under Company B (404 RLS) or Company A
    // (403)
    assertThat(otherHr.get(salariesUrl(otherCompanyId, empOneId)).statusCode()).isEqualTo(404);
    assertThat(otherHr.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(403);

    // Unauthenticated -> 401
    ApiClient anon = track(new ApiClient(port));
    assertThat(anon.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(401);
  }

  @Test
  void recordsAuditLogsForViewCreateUpdateDeleteWithoutLeakingValues() throws Exception {
    String secretSalary = "19876543";
    String secretBank = "998877665544";
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            json.writeValueAsString(
                Map.of(
                    "effectiveFrom",
                    "2026-01-01",
                    "baseSalary",
                    Long.parseLong(secretSalary),
                    "insuranceSalary",
                    10_000_000L,
                    "bankAccount",
                    secretBank)));
    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode c = json.readTree(created.body());
    String salaryId = c.get("id").asString();
    final long version = c.get("version").asLong();

    assertThat(hr.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(200);
    assertThat(
            hr.put(
                    salariesUrl(companyId, empOneId) + "/" + salaryId,
                    salaryBody("2026-01-01", 21_000_000L, 10_000_000L, 0L, 0L, 1, version))
                .statusCode())
        .isEqualTo(200);
    assertThat(hr.delete(salariesUrl(companyId, empOneId) + "/" + salaryId).statusCode())
        .isEqualTo(204);

    List<Map<String, Object>> logs =
        owner.queryForList(
            "select action, entity_id::text as entity_id, fields::text as fields from audit_log"
                + " where company_id = ?::uuid and entity_type = 'EMPLOYEE_SALARY'"
                + " order by occurred_at asc",
            companyId);
    List<String> actions = logs.stream().map(r -> String.valueOf(r.get("action"))).toList();
    assertThat(actions).contains("CREATE", "VIEW_SENSITIVE", "UPDATE", "DELETE");

    String allFields =
        logs.stream().map(r -> String.valueOf(r.get("fields"))).reduce("", String::concat);
    assertThat(allFields).doesNotContain(secretSalary).doesNotContain(secretBank);
    assertThat(allFields).contains("baseSalary");
  }

  private static void assertEncrypted(Object rawColumn, String plaintext) {
    assertThat(rawColumn).isInstanceOf(byte[].class);
    byte[] bytes = (byte[]) rawColumn;
    assertThat(bytes.length).isGreaterThan(28);
    assertThat(new String(bytes, StandardCharsets.UTF_8)).doesNotContain(plaintext);
  }

  private static String salariesUrl(String cid, String eid) {
    return "/api/v1/companies/" + cid + "/employees/" + eid + "/salaries";
  }

  private String salaryBody(
      String effectiveFrom,
      long baseSalary,
      long insuranceSalary,
      long taxableAllowance,
      long nonTaxableAllowance,
      int dependentsCount,
      Long version) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("effectiveFrom", effectiveFrom);
    body.put("baseSalary", baseSalary);
    body.put("insuranceSalary", insuranceSalary);
    body.put("taxableAllowance", taxableAllowance);
    body.put("nonTaxableAllowance", nonTaxableAllowance);
    body.put("dependentsCount", dependentsCount);
    if (version != null) {
      body.put("version", version);
    }
    return json.writeValueAsString(body);
  }

  private String createCompany() {
    String code = "S" + HrFixture.suffix().substring(0, 5);
    HttpResponse<String> r =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", code)));
    assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createUnit(String cid, String codePrefix, String name) {
    String code = codePrefix + HrFixture.suffix().substring(0, 4);
    HttpResponse<String> r =
        admin.post(
            "/api/v1/companies/" + cid + "/units",
            json.writeValueAsString(Map.of("code", code, "name", name, "type", "DEPARTMENT")));
    assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createEmployee(String cid, String uid, String name) {
    long n = SEQ.incrementAndGet();
    HttpResponse<String> r =
        admin.post(
            "/api/v1/employees",
            json.writeValueAsString(
                Map.of(
                    "companyId",
                    cid,
                    "unitId",
                    uid,
                    "fullName",
                    name,
                    "dateOfBirth",
                    "1994-03-15",
                    "gender",
                    "MALE",
                    "nationalId",
                    String.format("%012d", n),
                    "phone",
                    "09" + String.format("%08d", n % 100_000_000L),
                    "email",
                    "sal-emp-" + n + "@example.com",
                    "hireDate",
                    "2025-01-01",
                    "jobTitle",
                    "Nhân viên")));
    assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createStaffAccount(String cid, String uid, String roleName) {
    HttpResponse<String> roles = admin.get("/api/v1/companies/" + cid + "/roles");
    String roleId = null;
    for (JsonNode r : json.readTree(roles.body())) {
      if (roleName.equals(r.get("name").asString())) {
        roleId = r.get("id").asString();
        break;
      }
    }
    assertThat(roleId).isNotNull();
    return createAccountWithRoleId(cid, uid, roleId);
  }

  private String createCustomRole(
      String cid, String name, String scope, boolean viewSensitive, List<String> payrollActions) {
    List<Map<String, String>> perms =
        payrollActions.stream().map(a -> Map.of("feature", "PAYROLL", "action", a)).toList();
    HttpResponse<String> r =
        admin.post(
            "/api/v1/companies/" + cid + "/roles",
            json.writeValueAsString(
                Map.of(
                    "name",
                    name,
                    "scope",
                    scope,
                    "viewSensitive",
                    viewSensitive,
                    "permissions",
                    perms)));
    assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createAccountWithRoleId(String cid, String uid, String roleId) {
    long n = SEQ.incrementAndGet();
    String email = "sal-acc-" + n + "@example.com";
    Account acc =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("roleId", roleId);
    if (uid != null) {
      body.put("unitId", uid);
    }
    HttpResponse<String> assigned =
        admin.put(
            "/api/v1/accounts/" + acc.getId() + "/companies/" + cid + "/role",
            json.writeValueAsString(body));
    assertThat(assigned.statusCode()).as(assigned.body()).isIn(200, 201, 204);
    return email;
  }

  private ApiClient track(ApiClient c) {
    clients.add(c);
    return c;
  }
}
