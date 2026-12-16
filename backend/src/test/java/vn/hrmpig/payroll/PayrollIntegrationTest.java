package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * Integration tests for {@code payroll}: AST formula versions, dry-run, overtime rates,
 * effective-dated insurance/PIT/deduction tables, permissions, and cross-company RLS (US-30, US-31,
 * US-32, AC1–AC7).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class PayrollIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "payroll-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(975_000_000_000L);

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
  private ApiClient admin;
  private String companyId;
  private String otherCompanyId;
  private String unitId;
  private String otherUnitId;
  private ApiClient hr;
  private ApiClient manager;
  private String empInUnitId;
  private String empOtherUnitId;

  @BeforeEach
  void setUp() throws Exception {
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));

    String adminEmail = "pay-admin-" + SEQ.incrementAndGet() + "@example.com";
    Account adminAcc =
        new Account(adminEmail, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    adminAcc.grantSystemAdmin();
    accounts.save(adminAcc);
    admin = track(new ApiClient(port).login(adminEmail, PASSWORD));

    companyId = createCompany("YP");
    otherCompanyId = createCompany("YQ");
    unitId = createUnit(companyId, "U1", "Phòng A");
    otherUnitId = createUnit(companyId, "U2", "Phòng B");

    empInUnitId = createEmployee(companyId, unitId, "NV A");
    empOtherUnitId = createEmployee(companyId, otherUnitId, "NV B");

    String hrEmail = createStaffAccount(companyId, unitId, "HR");
    hr = track(new ApiClient(port).login(hrEmail, PASSWORD));

    String mgrEmail = createStaffAccount(companyId, unitId, "Quản lý");
    manager = track(new ApiClient(port).login(mgrEmail, PASSWORD));
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void savesNewFormulaVersionWithParsedAstAndRestoresOldVersion() throws Exception {
    String body =
        json.writeValueAsString(
            Map.of(
                "note",
                "Phiên bản đầu",
                "items",
                List.of(
                    Map.of(
                        "code",
                        "luong_theo_cong",
                        "name",
                        "Lương theo công",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        1,
                        "expression",
                        "luong_co_ban / cong_chuan * cong_thuc_te"))));
    HttpResponse<String> created =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", body);
    assertThat(created.statusCode()).isEqualTo(201);
    JsonNode v1 = json.readTree(created.body());
    assertThat(v1.get("versionNumber").asInt()).isEqualTo(1);
    assertThat(v1.get("active").asBoolean()).isTrue();
    assertThat(v1.get("items").get(0).get("ast").get("type").asString()).isEqualTo("binary");
    String v1Id = v1.get("id").asString();

    String body2 =
        json.writeValueAsString(
            Map.of(
                "expectedVersionNumber",
                1,
                "note",
                "Thêm phụ cấp",
                "items",
                List.of(
                    Map.of(
                        "code",
                        "tong",
                        "name",
                        "Tổng",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        1,
                        "expression",
                        "luong_co_ban + phu_cap"))));
    HttpResponse<String> created2 =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", body2);
    assertThat(created2.statusCode()).isEqualTo(201);
    assertThat(json.readTree(created2.body()).get("versionNumber").asInt()).isEqualTo(2);

    HttpResponse<String> stale =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", body2);
    assertThat(stale.statusCode()).isEqualTo(409);

    HttpResponse<String> restored =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/" + v1Id + "/restore", "{}");
    assertThat(restored.statusCode()).isEqualTo(201);
    assertThat(json.readTree(restored.body()).get("versionNumber").asInt()).isEqualTo(3);
    UUID cid = UUID.fromString(companyId);
    tenant.runAs(
        new TenantContext(organization.groupId(), Set.of(cid), false),
        () ->
            assertThat(payrollFacade.activeFormulaVersion(cid))
                .hasValueSatisfying(v -> assertThat(v.versionNumber()).isEqualTo(3)));
    assertThat(
            hr.get("/api/v1/companies/" + companyId + "/payroll-formula-sets/active").statusCode())
        .isEqualTo(200);
    assertThat(hr.get("/api/v1/companies/" + companyId + "/payroll-variables").statusCode())
        .isEqualTo(200);
  }

  @Test
  void rejectsCyclesAndUnknownVariablesAtExactOffset() throws Exception {
    String cycleBody =
        json.writeValueAsString(
            Map.of(
                "items",
                List.of(
                    Map.of(
                        "code",
                        "a",
                        "name",
                        "A",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        1,
                        "expression",
                        "b + 1"),
                    Map.of(
                        "code",
                        "b",
                        "name",
                        "B",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        2,
                        "expression",
                        "a * 2"))));
    HttpResponse<String> cycleResp =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", cycleBody);
    assertThat(cycleResp.statusCode()).isEqualTo(422);
    JsonNode cycleProblem = json.readTree(cycleResp.body());
    assertThat(cycleProblem.get("code").asString()).isEqualTo("PAYROLL_FORMULA_CYCLE");
    assertThat(cycleProblem.get("cycle")).hasSize(3);

    String unknownBody =
        json.writeValueAsString(
            Map.of(
                "items",
                List.of(
                    Map.of(
                        "code",
                        "k1",
                        "name",
                        "K1",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        1,
                        "expression",
                        "luong_co_ban + thuong_tet"))));
    HttpResponse<String> unknownResp =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", unknownBody);
    assertThat(unknownResp.statusCode()).isEqualTo(422);
    JsonNode unknownProblem = json.readTree(unknownResp.body());
    assertThat(unknownProblem.get("code").asString()).isEqualTo("PAYROLL_FORMULA_UNKNOWN_VARIABLE");
    assertThat(unknownProblem.get("startOffset").asInt()).isEqualTo(15);
    assertThat(unknownProblem.get("endOffset").asInt()).isEqualTo(25);
  }

  @Test
  void dryRunEvaluatesItemsWithInputBreakdownAndLeavesDbUnchanged() throws Exception {
    String dryRunBody =
        json.writeValueAsString(
            Map.of(
                "employeeId",
                empInUnitId,
                "month",
                "2026-06",
                "items",
                List.of(
                    Map.of(
                        "code",
                        "luong_theo_cong",
                        "name",
                        "Lương theo công",
                        "kind",
                        "TAXABLE_INCOME",
                        "displayOrder",
                        1,
                        "expression",
                        "luong_co_ban / cong_chuan * cong_thuc_te")),
                "variableOverrides",
                Map.of("luong_co_ban", 10_000_000, "cong_chuan", 23, "cong_thuc_te", 20)));

    long formulaCountBefore = count("select count(*) from pay_formula_set");
    HttpResponse<String> resp =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run", dryRunBody);
    assertThat(resp.statusCode()).isEqualTo(200);
    JsonNode dry = json.readTree(resp.body());
    assertThat(dry.get("items").get(0).get("amount").decimalValue())
        .isEqualByComparingTo(new BigDecimal("8695652"));
    assertThat(dry.get("items").get(0).get("inputsUsed").get("luong_co_ban").decimalValue())
        .isEqualByComparingTo(new BigDecimal("10000000"));
    assertThat(count("select count(*) from pay_formula_set")).isEqualTo(formulaCountBefore);
  }

  @Test
  void resolvesEffectiveTaxTablesByMonthAndRejectsOverlappingBrackets() throws Exception {
    String janBody =
        json.writeValueAsString(
            Map.of(
                "tableType",
                "FAMILY_DEDUCTION",
                "effectiveFrom",
                "2026-01-01",
                "familyDeduction",
                Map.of("selfDeduction", 11_000_000, "dependentDeduction", 4_400_000)));
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/payroll-tax-tables", janBody).statusCode())
        .isEqualTo(201);

    String julBody =
        json.writeValueAsString(
            Map.of(
                "tableType",
                "FAMILY_DEDUCTION",
                "effectiveFrom",
                "2026-07-01",
                "familyDeduction",
                Map.of("selfDeduction", 15_500_000, "dependentDeduction", 6_200_000)));
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/payroll-tax-tables", julBody).statusCode())
        .isEqualTo(201);
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/payroll-tax-tables", julBody).statusCode())
        .isEqualTo(409);

    HttpResponse<String> juneHttp =
        hr.get("/api/v1/companies/" + companyId + "/payroll-tax-tables/effective?month=2026-06");
    HttpResponse<String> julyHttp =
        hr.get("/api/v1/companies/" + companyId + "/payroll-tax-tables/effective?month=2026-07");
    assertThat(juneHttp.statusCode()).isEqualTo(200);
    assertThat(julyHttp.statusCode()).isEqualTo(200);
    assertThat(
            json.readTree(juneHttp.body())
                .get("familyDeduction")
                .get("familyDeduction")
                .get("selfDeduction")
                .decimalValue())
        .isEqualByComparingTo("11000000");
    assertThat(
            json.readTree(julyHttp.body())
                .get("familyDeduction")
                .get("familyDeduction")
                .get("selfDeduction")
                .decimalValue())
        .isEqualByComparingTo("15500000");

    UUID cid = UUID.fromString(companyId);
    tenant.runAs(
        new TenantContext(organization.groupId(), Set.of(cid), false),
        () -> {
          EffectiveTaxTablesDto june = payrollFacade.effectiveTaxTables(cid, YearMonth.of(2026, 6));
          EffectiveTaxTablesDto july = payrollFacade.effectiveTaxTables(cid, YearMonth.of(2026, 7));
          assertThat(june.familyDeduction().selfDeduction()).isEqualByComparingTo("11000000");
          assertThat(july.familyDeduction().selfDeduction()).isEqualByComparingTo("15500000");
        });

    String overlapPit =
        json.writeValueAsString(
            Map.of(
                "tableType",
                "PIT_BRACKET",
                "effectiveFrom",
                "2026-01-01",
                "pit",
                Map.of(
                    "brackets",
                    List.of(
                        Map.of("level", 1, "fromAmount", 0, "toAmount", 5_000_000, "ratePct", 5),
                        Map.of(
                            "level",
                            2,
                            "fromAmount",
                            4_000_000,
                            "toAmount",
                            10_000_000,
                            "ratePct",
                            10),
                        Map.of("level", 3, "fromAmount", 10_000_000, "ratePct", 15)))));
    HttpResponse<String> pitResp =
        hr.post("/api/v1/companies/" + companyId + "/payroll-tax-tables", overlapPit);
    assertThat(pitResp.statusCode()).isEqualTo(422);
    assertThat(json.readTree(pitResp.body()).get("code").asString())
        .isEqualTo("PAYROLL_TAX_BRACKET_OVERLAP");
  }

  @Test
  void updatesOvertimeRatesAndEnforcesRlsAndPermissions() throws Exception {
    HttpResponse<String> defaults =
        hr.get("/api/v1/companies/" + companyId + "/payroll-overtime-rates");
    assertThat(defaults.statusCode()).isEqualTo(200);
    assertThat(json.readTree(defaults.body()).get("weekdayRate").asInt()).isEqualTo(150);

    String updateOt =
        json.writeValueAsString(
            Map.of("weekdayRate", 160, "weeklyOffRate", 220, "holidayRate", 320));
    assertThat(
            hr.put("/api/v1/companies/" + companyId + "/payroll-overtime-rates", updateOt)
                .statusCode())
        .isEqualTo(200);
    UUID cid = UUID.fromString(companyId);
    tenant.runAs(
        new TenantContext(organization.groupId(), Set.of(cid), false),
        () -> assertThat(payrollFacade.overtimeRates(cid).weekdayRate()).isEqualTo(160));

    // Cross-company isolation: HR of company A cannot access company B
    assertThat(hr.get("/api/v1/companies/" + otherCompanyId + "/payroll-tax-tables").statusCode())
        .isEqualTo(403);
    // Manager without PAYROLL:VIEW gets 403
    assertThat(manager.get("/api/v1/companies/" + companyId + "/payroll-tax-tables").statusCode())
        .isEqualTo(403);
    // Unauthenticated gets 401
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/companies/" + companyId + "/payroll-tax-tables").statusCode())
          .isEqualTo(401);
    }
    assertThat(empOtherUnitId).isNotBlank();
  }

  @Test
  void rejectsInvalidMonthAndNullFormulaItemsAndNormalizesPaddedInsuranceCodes() throws Exception {
    HttpResponse<String> badMonth =
        hr.get("/api/v1/companies/" + companyId + "/payroll-tax-tables/effective?month=2026-13");
    assertThat(badMonth.statusCode()).isEqualTo(400);
    assertThat(json.readTree(badMonth.body()).get("code").asString())
        .isEqualTo("COMMON_VALIDATION_FAILED");

    HttpResponse<String> nullSaveItem =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", "{\"items\":[null]}");
    assertThat(nullSaveItem.statusCode()).isEqualTo(400);
    assertThat(json.readTree(nullSaveItem.body()).get("code").asString())
        .isEqualTo("COMMON_VALIDATION_FAILED");

    String nullDryRunBody =
        json.writeValueAsString(
            Map.of(
                "employeeId",
                empInUnitId,
                "month",
                "2026-06",
                "items",
                java.util.Arrays.asList((Object) null)));
    HttpResponse<String> nullDryRun =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run", nullDryRunBody);
    assertThat(nullDryRun.statusCode()).isEqualTo(400);
    assertThat(json.readTree(nullDryRun.body()).get("code").asString())
        .isEqualTo("COMMON_VALIDATION_FAILED");

    String paddedInsBody =
        json.writeValueAsString(
            Map.of(
                "tableType",
                "INSURANCE",
                "effectiveFrom",
                "2026-01-01",
                "insurance",
                Map.of(
                    "items",
                    List.of(
                        Map.of("code", " BHXH ", "employeeRatePct", 8, "capAmount", 40_000_000),
                        Map.of("code", " BHYT", "employeeRatePct", 1.5, "capAmount", 20_000_000),
                        Map.of("code", "BHTN ", "employeeRatePct", 1, "capAmount", 99_200_000)))));
    HttpResponse<String> savedIns =
        hr.post("/api/v1/companies/" + companyId + "/payroll-tax-tables", paddedInsBody);
    assertThat(savedIns.statusCode()).isEqualTo(201);
    JsonNode insItems = json.readTree(savedIns.body()).get("insurance").get("items");
    assertThat(insItems.get(0).get("code").asString()).isEqualTo("BHXH");
    assertThat(insItems.get(1).get("code").asString()).isEqualTo("BHYT");
    assertThat(insItems.get(2).get("code").asString()).isEqualTo("BHTN");

    String dryRunBhyt =
        json.writeValueAsString(
            Map.of(
                "employeeId",
                empInUnitId,
                "month",
                "2026-06",
                "items",
                List.of(
                    Map.of(
                        "code",
                        "bhyt_nld",
                        "name",
                        "BHYT NLĐ",
                        "kind",
                        "DEDUCTION",
                        "displayOrder",
                        1,
                        "expression",
                        "min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld")),
                "variableOverrides",
                Map.of("luong_dong_bh", 30_000_000)));
    HttpResponse<String> dryResp =
        hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run", dryRunBhyt);
    assertThat(dryResp.statusCode()).isEqualTo(200);
    assertThat(json.readTree(dryResp.body()).get("items").get(0).get("amount").decimalValue())
        .isEqualByComparingTo("300000");
  }

  private String createCompany(String prefix) throws Exception {
    long n = SEQ.incrementAndGet();
    String code = prefix + (n % 100_000);
    HttpResponse<String> r =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", code)));
    assertThat(r.statusCode()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  @Test
  void payrollEmployeesLookupScopedToCallerWithoutEmployeesView() throws Exception {
    String payrollOnlyRoleId =
        createCustomRole(
            companyId,
            "Payroll Unit Viewer",
            "UNIT",
            List.of(Map.of("feature", "PAYROLL", "action", "VIEW")));
    String noPayrollRoleId =
        createCustomRole(
            companyId,
            "Employee Viewer Only",
            "COMPANY",
            List.of(Map.of("feature", "EMPLOYEES", "action", "VIEW")));

    String payrollViewerEmail = assignCustomAccount(companyId, unitId, payrollOnlyRoleId);
    String noPayrollEmail = assignCustomAccount(companyId, null, noPayrollRoleId);

    ApiClient payrollViewer = track(new ApiClient(port).login(payrollViewerEmail, PASSWORD));
    ApiClient noPayrollViewer = track(new ApiClient(port).login(noPayrollEmail, PASSWORD));

    HttpResponse<String> directEmployees =
        payrollViewer.get("/api/v1/employees?companyId=" + companyId);
    assertThat(directEmployees.statusCode()).isEqualTo(200);
    assertThat(json.readTree(directEmployees.body()).get("content")).isEmpty();

    HttpResponse<String> scopedLookup =
        payrollViewer.get("/api/v1/companies/" + companyId + "/payroll-employees?q=NV");
    assertThat(scopedLookup.statusCode()).as(scopedLookup.body()).isEqualTo(200);
    JsonNode items = json.readTree(scopedLookup.body());
    assertThat(items).hasSize(1);
    assertThat(items.get(0).get("id").asString()).isEqualTo(empInUnitId);
    assertThat(items.get(0).get("fullName").asString()).isEqualTo("NV A");

    HttpResponse<String> forbiddenLookup =
        noPayrollViewer.get("/api/v1/companies/" + companyId + "/payroll-employees");
    assertThat(forbiddenLookup.statusCode()).isEqualTo(403);
  }

  private String createCustomRole(
      String cid, String name, String scope, List<Map<String, String>> perms) throws Exception {
    Map<String, Object> body = new java.util.LinkedHashMap<>();
    body.put("name", name + " " + SEQ.incrementAndGet());
    body.put("scope", scope);
    body.put("viewSensitive", false);
    body.put("permissions", perms);
    HttpResponse<String> r =
        admin.post("/api/v1/companies/" + cid + "/roles", json.writeValueAsString(body));
    assertThat(r.statusCode()).as(r.body()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String assignCustomAccount(String cid, String uid, String roleId) throws Exception {
    long n = SEQ.incrementAndGet();
    String email = "acc-" + n + "@example.com";
    Account acc =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    Map<String, Object> body = new java.util.LinkedHashMap<>();
    body.put("roleId", roleId);
    if (uid != null) {
      body.put("unitId", uid);
    }
    HttpResponse<String> assigned =
        admin.put(
            "/api/v1/accounts/" + acc.getId() + "/companies/" + cid + "/role",
            json.writeValueAsString(body));
    assertThat(assigned.statusCode()).isIn(200, 201, 204);
    return email;
  }

  private String createUnit(String cid, String code, String name) throws Exception {
    HttpResponse<String> r =
        admin.post(
            "/api/v1/companies/" + cid + "/units",
            json.writeValueAsString(Map.of("code", code, "name", name, "type", "DEPARTMENT")));
    assertThat(r.statusCode()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createEmployee(String cid, String uid, String name) throws Exception {
    long n = SEQ.incrementAndGet();
    String email = "emp-" + n + "@example.com";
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
                    "1995-05-05",
                    "gender",
                    "MALE",
                    "nationalId",
                    String.format("%012d", n),
                    "phone",
                    "09" + String.format("%08d", n % 100_000_000L),
                    "email",
                    email,
                    "hireDate",
                    "2025-01-01",
                    "jobTitle",
                    "Nhân viên")));
    assertThat(r.statusCode()).isEqualTo(201);
    return json.readTree(r.body()).get("id").asString();
  }

  private String createStaffAccount(String cid, String uid, String roleName) throws Exception {
    long n = SEQ.incrementAndGet();
    String email = "acc-" + n + "@example.com";
    final Account acc =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    HttpResponse<String> roles = admin.get("/api/v1/companies/" + cid + "/roles");
    String roleId = null;
    for (JsonNode r : json.readTree(roles.body())) {
      if (roleName.equals(r.get("name").asString())) {
        roleId = r.get("id").asString();
        break;
      }
    }
    assertThat(roleId).isNotNull();
    Map<String, Object> body = new java.util.LinkedHashMap<>();
    body.put("roleId", roleId);
    if ("Quản lý".equals(roleName)) {
      body.put("unitId", uid);
    }
    HttpResponse<String> assigned =
        admin.put(
            "/api/v1/accounts/" + acc.getId() + "/companies/" + cid + "/role",
            json.writeValueAsString(body));
    assertThat(assigned.statusCode()).isIn(200, 201, 204);
    return email;
  }

  private ApiClient track(ApiClient c) {
    clients.add(c);
    return c;
  }

  private static long count(String sql, Object... args) {
    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    Long value = owner.queryForObject(sql, Long.class, args);
    return value == null ? 0 : value;
  }
}
