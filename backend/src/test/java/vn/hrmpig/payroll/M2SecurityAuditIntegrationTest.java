package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.payroll.PayrollRunTestWorld.Person;
import vn.hrmpig.support.AbstractApiIntegrationTest;

/**
 * M2 security verification (TASK-079, AC3, TC-05, TC-08): T-11 audit logs for payroll rule
 * mutations, 100% ENABLE RLS + policy across all company-scoped tables and FORCE RLS on {@code
 * pay_*} tables, no-store headers on M2 sensitive endpoints, and SEC-14 Excel formula
 * neutralization on payroll exports.
 */
class M2SecurityAuditIntegrationTest extends AbstractApiIntegrationTest {

  private static final Set<String> NON_COMPANY_TABLES =
      Set.of(
          "flyway_schema_history",
          "org_group",
          "iam_account",
          "iam_known_device",
          "iam_one_time_token",
          "event_publication");

  @Test
  void recordsAuditLogsForPayrollFormulaTaxTableAndOvertimeRateMutations() {
    PayrollRunTestWorld world = new PayrollRunTestWorld(fx, owner, json, "SA");
    String base = "/api/v1/companies/" + world.companyId;

    // 1. Formula saveNewVersion & restoreVersion -> audit_log PAYROLL_FORMULA_SET
    String v1Id = fx.read(world.hr.get(base + "/payroll-formula-sets/active")).get("id").asString();
    String saveV2 =
        """
        {"expectedVersionNumber":1,"note":"v2 audit","items":[
          {"code":"luong_cb","name":"Lương CB","kind":"TAXABLE_INCOME",
           "displayOrder":1,"expression":"luong_co_ban"}]}\
        """;
    assertThat(world.hr.post(base + "/payroll-formula-sets", saveV2).statusCode()).isEqualTo(201);
    assertThat(
            world.hr.post(base + "/payroll-formula-sets/" + v1Id + "/restore", "{}").statusCode())
        .isEqualTo(201);

    // 2. TaxTable create / update / delete -> audit_log PAYROLL_TAX_TABLE
    String createTax =
        """
        {"tableType":"FAMILY_DEDUCTION","effectiveFrom":"2028-01-01","note":"2028",
         "familyDeduction":{"selfDeduction":15500000,"dependentDeduction":6200000}}\
        """;
    HttpResponse<String> taxCreated = world.hr.post(base + "/payroll-tax-tables", createTax);
    assertThat(taxCreated.statusCode()).isEqualTo(201);
    JsonNode taxNode = fx.read(taxCreated);
    String taxId = taxNode.get("id").asString();
    String updateTax =
        """
        {"tableType":"FAMILY_DEDUCTION","effectiveFrom":"2028-01-01","note":"2028-upd",
         "version":%d,"familyDeduction":{"selfDeduction":16000000,"dependentDeduction":6400000}}\
        """
            .formatted(taxNode.get("version").asLong());
    assertThat(world.hr.put(base + "/payroll-tax-tables/" + taxId, updateTax).statusCode())
        .isEqualTo(200);
    assertThat(world.hr.delete(base + "/payroll-tax-tables/" + taxId).statusCode()).isEqualTo(204);

    // 3. OvertimeRate update -> audit_log PAYROLL_OVERTIME_RATE
    String otReq = "{\"weekdayRate\":160,\"weeklyOffRate\":210,\"holidayRate\":310}";
    assertThat(world.hr.put(base + "/payroll-overtime-rates", otReq).statusCode()).isEqualTo(200);

    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'PAYROLL_FORMULA_SET'",
                world.companyId))
        .isGreaterThanOrEqualTo(3);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'PAYROLL_TAX_TABLE' and action = 'CREATE'",
                world.companyId))
        .isGreaterThanOrEqualTo(4);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'PAYROLL_TAX_TABLE' and action = 'UPDATE'",
                world.companyId))
        .isGreaterThanOrEqualTo(1);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'PAYROLL_TAX_TABLE' and action = 'DELETE'",
                world.companyId))
        .isGreaterThanOrEqualTo(1);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'PAYROLL_OVERTIME_RATE' and action = 'UPDATE'",
                world.companyId))
        .isGreaterThanOrEqualTo(1);
  }

  @Test
  void enforcesRlsOnAllCompanyTablesNoStoreHeadersAndSafePayrollExports() throws Exception {
    // 1. Every company-scoped table in PostgreSQL enables RLS + active policy (SEC-08),
    //    and every payroll table additionally enforces FORCE ROW LEVEL SECURITY.
    List<Map<String, Object>> tables =
        owner.queryForList(
            "select c.relname as name, c.relrowsecurity as rls,"
                + " c.relforcerowsecurity as force_rls,"
                + " (select count(*) from pg_policies p"
                + "   where p.schemaname = 'public' and p.tablename = c.relname) as policy_count"
                + " from pg_class c join pg_namespace n on n.oid = c.relnamespace"
                + " where n.nspname = 'public' and c.relkind = 'r'");
    List<Map<String, Object>> companyTables =
        tables.stream().filter(t -> !NON_COMPANY_TABLES.contains(t.get("name"))).toList();
    assertThat(companyTables).hasSizeGreaterThanOrEqualTo(78);
    assertThat(companyTables)
        .allSatisfy(t -> {
          String name = (String) t.get("name");
          assertThat((Boolean) t.get("rls"))
              .as("Table %s must enable row level security", name)
              .isTrue();
          assertThat(((Number) t.get("policy_count")).longValue())
              .as("Table %s must define at least one RLS policy", name)
              .isGreaterThanOrEqualTo(1L);
          if (name.startsWith("pay_")) {
            assertThat((Boolean) t.get("force_rls"))
                .as("Payroll table %s must force row level security", name)
                .isTrue();
          }
        });

    // 2. Payroll sensitive endpoints set no-store / nosniff / DENY and neutralize Excel formulas
    PayrollRunTestWorld world = new PayrollRunTestWorld(fx, owner, json, "SB");
    Person hostile = world.createPerson("=SUM(1,2) Nguyễn", "Nhân viên", false);
    Person approver = world.createPerson("Trần Duyệt", "Quản lý", true);
    world.seedSalary(hostile.empId(), 18_000_000L, 18_000_000L, 0L, 0L, 0, "001122334455");
    world.configureApprovalRoute(approver.empId());
    world.closeTimesheet("2027-03", hostile.empId());

    String runId = world.createAndAwaitReady("2027-03").get("id").asString();
    JsonNode slip = world.findSlip(runId, hostile.empId());
    assertThat(
            world
                .hr
                .patch(
                    world.runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString(),
                    ("{\"version\":%d,\"bonusAmount\":0,\"otherDeductionAmount\":0,"
                            + "\"adjustmentNote\":\"+cmd|' /C calc'!A0\"}")
                        .formatted(slip.get("version").asLong()))
                .statusCode())
        .isEqualTo(200);

    long ver = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    String reqId = world.submit(runId, ver).get("workflowRequestId").asString();
    assertThat(approver.client().post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(
                    fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("status").asString())
                .isEqualTo("APPROVED"));
    long appVer = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(world.runsUrl() + "/" + runId + "/close", "{\"version\":" + appVer + "}")
                .statusCode())
        .isEqualTo(200);

    assertNoStoreHeaders(
        world.hr.get(
            "/api/v1/companies/"
                + world.companyId
                + "/employees/"
                + hostile.empId()
                + "/salaries"));
    assertNoStoreHeaders(world.hr.get(world.runsUrl() + "/" + runId + "/payslips"));
    HttpResponse<byte[]> summaryXlsx = world.hr.getBytes(world.runsUrl() + "/" + runId + "/export");
    assertNoStoreHeaders(summaryXlsx);
    HttpResponse<byte[]> bankXlsx =
        world.hr.getBytes(world.runsUrl() + "/" + runId + "/bank-export");
    assertNoStoreHeaders(bankXlsx);

    HttpResponse<String> myListRes = hostile.client().get("/api/v1/my-payslips");
    assertNoStoreHeaders(myListRes);
    String mySlipId = fx.read(myListRes).get(0).get("id").asString();
    assertNoStoreHeaders(hostile.client().getBytes("/api/v1/my-payslips/" + mySlipId + "/pdf"));

    // Verify SEC-14 formula neutralization on both summary & bank payout Excel exports
    assertSafeFormulaPrefix(summaryXlsx.body(), "'=SUM(1,2) Nguyễn", "'+cmd|' /C calc'!A0");
    assertSafeFormulaPrefix(bankXlsx.body(), "'=SUM(1,2) Nguyễn");
  }

  private static void assertNoStoreHeaders(HttpResponse<?> res) {
    assertThat(res.statusCode()).isEqualTo(200);
    assertThat(res.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
    assertThat(res.headers().firstValue("X-Frame-Options")).contains("DENY");
    assertThat(res.headers().firstValue("Cache-Control"))
        .isPresent()
        .get()
        .asString()
        .containsIgnoringCase("no-store");
  }

  private static void assertSafeFormulaPrefix(byte[] xlsx, String... expectedEscapedValues)
      throws Exception {
    StringBuilder allStrings = new StringBuilder();
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
      Sheet sheet = wb.getSheetAt(0);
      for (int r = 0; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        if (row == null) {
          continue;
        }
        for (Cell cell : row) {
          if (cell.getCellType() == CellType.STRING) {
            String value = cell.getStringCellValue();
            assertThat(value).doesNotStartWith("=").doesNotStartWith("+");
            allStrings.append(value).append('\n');
          }
        }
      }
    }
    for (String expected : expectedEscapedValues) {
      assertThat(allStrings.toString()).contains(expected);
    }
  }
}
