package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;

/**
 * Integration tests for employee salary profiles (TASK-075, US-33, BR-03): effective-dated lookup,
 * AES-256-GCM encryption at rest, SENSITIVE:VIEW & scope enforcement, cross-company RLS, audit
 * logging, PayrollFacade, and DryRunService salary fallback.
 */
class EmployeeSalaryIntegrationTest extends AbstractApiIntegrationTest {

  private static final List<Map<String, String>> ALL_PAYROLL =
      List.of("VIEW", "CREATE", "UPDATE", "DELETE").stream()
          .map(a -> Map.of("feature", "PAYROLL", "action", a))
          .toList();

  @Autowired private PayrollFacade payrollFacade;
  @Autowired private CurrentTenant tenant;

  private String companyId;
  private String otherCompanyId;
  private String empOneId;
  private String empTwoId;
  private ApiClient hr;
  private ApiClient otherHr;
  private ApiClient payrollNoSensitive;
  private ApiClient unitScopedSensitive;
  private ApiClient manager;

  @BeforeEach
  void setUp() {
    companyId = fx.newCompany("S" + HrFixture.suffix().substring(0, 5));
    otherCompanyId = fx.newCompany("Q" + HrFixture.suffix().substring(0, 5));
    String unitOneId = fx.newUnit(companyId, "U1" + HrFixture.suffix().substring(0, 4), "Phòng A");
    String unitTwoId = fx.newUnit(companyId, "U2" + HrFixture.suffix().substring(0, 4), "Phòng B");
    empOneId = fx.newEmployee(companyId, unitOneId);
    empTwoId = fx.newEmployee(companyId, unitTwoId);

    hr = fx.userWithRole(companyId, "HR");
    otherHr = fx.userWithRole(otherCompanyId, "HR");
    manager = fx.userWithRole(companyId, "Quản lý");
    payrollNoSensitive = fx.userWithCustomRole(companyId, "COMPANY", null, false, ALL_PAYROLL);
    unitScopedSensitive = fx.userWithCustomRole(companyId, "UNIT", unitOneId, true, ALL_PAYROLL);
  }

  @Test
  void resolvesEffectiveSalaryByDateAndOrdersHistoryNewestFirst() {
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
    JsonNode marchBody = fx.read(march);
    assertThat(marchBody.get("effective").get("baseSalary").asLong()).isEqualTo(10_000_000L);
    assertThat(marchBody.get("history")).hasSize(2);
    assertThat(marchBody.get("history").get(0).get("effectiveFrom").asString())
        .isEqualTo("2026-04-01");
    assertThat(marchBody.get("history").get(1).get("effectiveFrom").asString())
        .isEqualTo("2026-01-01");

    HttpResponse<String> april = hr.get(salariesUrl(companyId, empOneId) + "?asOf=2026-04-30");
    assertThat(april.statusCode()).isEqualTo(200);
    JsonNode aprilBody = fx.read(april);
    assertThat(aprilBody.get("effective").get("baseSalary").asLong()).isEqualTo(12_000_000L);
    assertThat(aprilBody.get("effective").get("insuranceSalary").asLong()).isEqualTo(11_000_000L);
    assertThat(aprilBody.get("effective").get("taxableAllowance").asLong()).isEqualTo(1_500_000L);
    assertThat(aprilBody.get("effective").get("nonTaxableAllowance").asLong()).isEqualTo(730_000L);
    assertThat(aprilBody.get("effective").get("dependentsCount").asInt()).isEqualTo(2);

    HttpResponse<String> before = hr.get(salariesUrl(companyId, empOneId) + "?asOf=2025-12-31");
    assertThat(before.statusCode()).isEqualTo(200);
    assertThat(fx.read(before).get("effective").isNull()).isTrue();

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
            fx.write(Map.of("employeeId", empOneId, "month", "2026-04", "items", draftItems)));
    assertThat(dryApr.statusCode()).as(dryApr.body()).isEqualTo(200);
    JsonNode dryAprNode = fx.read(dryApr);
    assertThat(dryAprNode.get("items").get(0).get("amount").asLong()).isEqualTo(13_500_000L);
    assertThat(varSource(dryAprNode, "luong_co_ban")).isEqualTo("SALARY");

    HttpResponse<String> dryMar =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            fx.write(Map.of("employeeId", empOneId, "month", "2026-03", "items", draftItems)));
    assertThat(dryMar.statusCode()).isEqualTo(200);
    assertThat(fx.read(dryMar).get("items").get(0).get("amount").asLong()).isEqualTo(11_000_000L);

    HttpResponse<String> dryOverride =
        hr.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            fx.write(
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
    JsonNode dryOvNode = fx.read(dryOverride);
    assertThat(dryOvNode.get("items").get(0).get("amount").asLong()).isEqualTo(21_500_000L);
    assertThat(varSource(dryOvNode, "luong_co_ban")).isEqualTo("MANUAL");

    HttpResponse<String> dryNoSens =
        payrollNoSensitive.post(
            "/api/v1/companies/" + companyId + "/payroll-formula-sets/dry-run",
            fx.write(Map.of("employeeId", empOneId, "month", "2026-04", "items", draftItems)));
    assertThat(dryNoSens.statusCode()).isEqualTo(200);
    JsonNode dryNoSensNode = fx.read(dryNoSens);
    assertThat(dryNoSensNode.get("items").get(0).get("amount").asLong()).isZero();
    assertThat(varSource(dryNoSensNode, "luong_co_ban")).isEqualTo("DEFAULT");
  }

  @Test
  void crudEncryptsSensitiveColumnsAtRestAndEnforcesValidationAndConflicts() {
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            fx.write(
                Map.ofEntries(
                    Map.entry("effectiveFrom", "2026-02-01"),
                    Map.entry("baseSalary", 15_500_000L),
                    Map.entry("insuranceSalary", 12_000_000L),
                    Map.entry("taxableAllowance", 850_000L),
                    Map.entry("nonTaxableAllowance", 730_000L),
                    Map.entry("allowanceDetail", "Ăn trưa 730k"),
                    Map.entry("dependentsCount", 0),
                    Map.entry("bankAccount", "001122334455"),
                    Map.entry("bankName", "Vietcombank"),
                    Map.entry("bankBranch", "CN Hà Nội"),
                    Map.entry("note", "Hợp đồng mới"))));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode c = fx.read(created);
    String salaryId = c.get("id").asString();
    final long version = c.get("version").asLong();

    Map<String, Object> raw =
        owner.queryForMap(
            "select base_salary, insurance_salary, taxable_allowance, non_taxable_allowance,"
                + " allowance_detail, bank_account from pay_employee_salary where id = ?::uuid",
            salaryId);
    assertEncrypted(raw.get("base_salary"), "15500000");
    assertEncrypted(raw.get("insurance_salary"), "12000000");
    assertEncrypted(raw.get("taxable_allowance"), "850000");
    assertEncrypted(raw.get("non_taxable_allowance"), "730000");
    assertEncrypted(raw.get("allowance_detail"), "Ăn trưa 730k");
    assertEncrypted(raw.get("bank_account"), "001122334455");

    HttpResponse<String> dup =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-02-01", 10_000_000L, 10_000_000L, 0L, 0L, 0, null));
    assertThat(dup.statusCode()).isEqualTo(409);
    assertThat(fx.read(dup).get("code").asString())
        .isEqualTo("PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS");

    HttpResponse<String> negative =
        hr.post(
            salariesUrl(companyId, empOneId), salaryBody("2026-03-01", -1L, 0L, 0L, 0L, 0, null));
    assertThat(negative.statusCode()).isIn(400, 422);

    HttpResponse<String> updated =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + salaryId,
            salaryBody("2026-02-01", 0L, 0L, 0L, 0L, 50, version));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    JsonNode u = fx.read(updated);
    assertThat(u.get("baseSalary").asLong()).isZero();
    assertThat(u.get("dependentsCount").asInt()).isEqualTo(50);

    HttpResponse<String> stale =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + salaryId,
            salaryBody("2026-02-01", 1_000_000L, 0L, 0L, 0L, 0, version));
    assertThat(stale.statusCode()).isEqualTo(409);

    HttpResponse<String> missingVersion =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + salaryId,
            salaryBody("2026-02-01", 1_000_000L, 0L, 0L, 0L, 0, null));
    assertThat(missingVersion.statusCode()).isEqualTo(400);

    HttpResponse<String> second =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-06-01", 18_000_000L, 12_000_000L, 0L, 0L, 0, null));
    assertThat(second.statusCode()).isEqualTo(201);
    JsonNode secondNode = fx.read(second);
    HttpResponse<String> putDup =
        hr.put(
            salariesUrl(companyId, empOneId) + "/" + secondNode.get("id").asString(),
            salaryBody(
                "2026-02-01",
                18_000_000L,
                12_000_000L,
                0L,
                0L,
                0,
                secondNode.get("version").asLong()));
    assertThat(putDup.statusCode()).isEqualTo(409);
    assertThat(fx.read(putDup).get("code").asString())
        .isEqualTo("PAYROLL_SALARY_EFFECTIVE_DATE_EXISTS");
    assertThat(
            hr.delete(salariesUrl(companyId, empOneId) + "/" + secondNode.get("id").asString())
                .statusCode())
        .isEqualTo(204);

    assertThat(hr.delete(salariesUrl(companyId, empOneId) + "/" + salaryId).statusCode())
        .isEqualTo(204);
    assertThat(fx.read(hr.get(salariesUrl(companyId, empOneId))).get("history")).isEmpty();
  }

  @Test
  void blocksCallersWithoutSensitiveViewOutOfScopeOrCrossCompany() {
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            salaryBody("2026-01-01", 10_000_000L, 10_000_000L, 0L, 0L, 0, null));
    assertThat(created.statusCode()).isEqualTo(201);
    String salaryId = fx.read(created).get("id").asString();
    long version = fx.read(created).get("version").asLong();

    assertThat(manager.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(403);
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

    assertThat(unitScopedSensitive.get(salariesUrl(companyId, empOneId)).statusCode())
        .isEqualTo(200);
    HttpResponse<String> outOfScope = unitScopedSensitive.get(salariesUrl(companyId, empTwoId));
    assertThat(outOfScope.statusCode()).isEqualTo(403);
    assertThat(fx.read(outOfScope).get("code").asString())
        .isEqualTo("PAYROLL_EMPLOYEE_OUT_OF_SCOPE");

    assertThat(otherHr.get(salariesUrl(otherCompanyId, empOneId)).statusCode()).isEqualTo(404);
    assertThat(otherHr.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(403);

    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get(salariesUrl(companyId, empOneId)).statusCode()).isEqualTo(401);
    }
  }

  @Test
  void recordsAuditLogsForViewCreateUpdateDeleteWithoutLeakingValues() {
    String secretSalary = "19876543";
    String secretBank = "998877665544";
    HttpResponse<String> created =
        hr.post(
            salariesUrl(companyId, empOneId),
            fx.write(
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
    JsonNode c = fx.read(created);
    String salaryId = c.get("id").asString();
    long version = c.get("version").asLong();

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
            "select action, fields::text as fields from audit_log"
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

  private static String varSource(JsonNode dryRun, String code) {
    for (JsonNode v : dryRun.get("resolvedVariables")) {
      if (code.equals(v.get("code").asString())) {
        return v.get("source").asString();
      }
    }
    throw new AssertionError("Variable not found: " + code);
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
    return fx.write(body);
  }
}
