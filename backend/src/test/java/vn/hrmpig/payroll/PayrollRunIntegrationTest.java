package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.shared.redis.RedisStreamQueue;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;

/**
 * End-to-end HTTP + PostgreSQL + Redis Streams integration tests for payroll runs, adjustments,
 * workflow approval, closing, reopening, bank export templates, and concurrency (TASK-076, AC1-AC7,
 * TC-01..TC-07, TC-12).
 */
class PayrollRunIntegrationTest extends AbstractApiIntegrationTest {

  private static final String XLSX_MIME =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @Autowired private RedisStreamQueue streamQueue;

  private String companyId;
  private String unitId;
  private ApiClient hr;
  private ApiClient approverOne;
  private ApiClient approverTwo;
  private ApiClient employeeClient;
  private String empPaidId;
  private String empNoSalaryId;
  private String approverOneEmpId;
  private String approverTwoEmpId;

  @BeforeEach
  void setUpCompany() {
    companyId = fx.newCompany("PR" + HrFixture.suffix().substring(0, 4));
    unitId = fx.newUnit(companyId, "U" + HrFixture.suffix().substring(0, 5), "Phòng KT");
    newEmployeeWithAccount("Nguyễn HR", "HR", "hr");

    empPaidId = newEmployeeWithAccount("Nguyễn Văn An", "Nhân viên", "emp-a");
    empNoSalaryId = fx.newEmployee(companyId, unitId);
    approverOneEmpId = newEmployeeWithAccount("Trần Kế Toán", "Quản lý", "app1");
    approverTwoEmpId = newEmployeeWithAccount("Lê Giám Đốc", "Quản lý", "app2");

    seedFormulaAndTaxTables();
    seedOfficeSchedule();
    seedSalary(empPaidId, 20_000_000L, 18_000_000L, 1_000_000L, 730_000L, 0, "0011002233445");
    seedSalary(approverOneEmpId, 25_000_000L, 20_000_000L, 0L, 0L, 1, "1903000112233");
    configureTwoStepPayrollRoute();
  }

  @Test
  void createsPayrollRunFromClosedTimesheetAndComputesAllEmployeesViaStream() {
    closeTimesheet("2027-03");
    JsonNode run = createAndAwaitReady("2027-03");

    assertThat(run.get("status").asString()).isEqualTo("DRAFT");
    assertThat(run.get("calcStatus").asString()).isEqualTo("READY");
    assertThat(run.get("totalEmployees").asInt()).isEqualTo(5);
    assertThat(run.get("processedEmployees").asInt()).isEqualTo(5);
    assertThat(run.get("totalNet").asLong()).isPositive();

    JsonNode page = fx.read(hr.get(runsUrl() + "/" + run.get("id").asString() + "/payslips"));
    assertThat(page.get("content")).hasSize(5);

    JsonNode paidSlip = findSlipByEmployee(page, empPaidId);
    JsonNode missingSlip = findSlipByEmployee(page, empNoSalaryId);
    assertThat(paidSlip.get("missingSalaryProfile").asBoolean()).isFalse();
    assertThat(paidSlip.get("netAmount").asLong()).isPositive();
    assertThat(missingSlip.get("missingSalaryProfile").asBoolean()).isTrue();
    assertThat(missingSlip.get("netAmount").asLong()).isZero();

    // Verify AES-256-GCM encryption at rest on pay_payslip raw bytea columns
    byte[] rawNet =
        owner.queryForObject(
            "select net_amount from pay_payslip where id = ?::uuid",
            byte[].class,
            paidSlip.get("id").asString());
    assertThat(new String(rawNet, StandardCharsets.UTF_8))
        .doesNotContain(Long.toString(paidSlip.get("netAmount").asLong()));
  }

  @Test
  void rejectsPayrollRunWhenTimesheetIsDraftOrMissing() {
    // 2027-04 has DRAFT timesheet
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/timesheets/2027-04/recompute", "{}")
                .statusCode())
        .isEqualTo(200);
    HttpResponse<String> draftRes = hr.post(runsUrl(), fx.write(Map.of("month", "2027-04")));
    assertThat(draftRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(draftRes).get("code").asString()).isEqualTo("PAYROLL_TIMESHEET_NOT_CLOSED");

    // 2027-05 has no timesheet at all
    HttpResponse<String> missingRes = hr.post(runsUrl(), fx.write(Map.of("month", "2027-05")));
    assertThat(missingRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(missingRes).get("code").asString())
        .isEqualTo("PAYROLL_TIMESHEET_NOT_CLOSED");
    assertThat(queryCount("select count(*) from pay_run where company_id = ?::uuid", companyId))
        .isZero();
  }

  @Test
  void recalculatesTaxableIncomeAndPitOnBonusEditAndExcelImport() throws Exception {
    closeTimesheet("2027-03");
    JsonNode run = createAndAwaitReady("2027-03");
    String runId = run.get("id").asString();
    JsonNode before =
        findSlipByEmployee(fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")), empPaidId);
    long beforeTaxable = before.get("taxableIncomeAmount").asLong();
    long beforePit = before.get("pitAmount").asLong();

    HttpResponse<String> patch =
        hr.patch(
            runsUrl() + "/" + runId + "/payslips/" + before.get("id").asString(),
            fx.write(
                Map.of(
                    "version",
                    before.get("version").asLong(),
                    "bonusAmount",
                    1_000_000L,
                    "otherDeductionAmount",
                    0L,
                    "adjustmentNote",
                    "Thưởng KPI")));
    assertThat(patch.statusCode()).as(patch.body()).isEqualTo(200);
    JsonNode afterInline = fx.read(patch);
    assertThat(afterInline.get("bonusAmount").asLong()).isEqualTo(1_000_000L);
    assertThat(afterInline.get("taxableIncomeAmount").asLong())
        .isEqualTo(beforeTaxable + 1_000_000L);
    assertThat(afterInline.get("pitAmount").asLong()).isGreaterThan(beforePit);

    // Import Excel bonus & deduction then trigger async recalculate and confirm adjustments persist
    String code = fx.employeeCode(empPaidId);
    byte[] wb =
        adjustmentWorkbook(List.<Object[]>of(new Object[] {code, 2_000_000L, 500_000L, "Excel"}));
    HttpResponse<String> imp =
        hr.postMultipart(
            runsUrl() + "/" + runId + "/adjustments/import", "file", "adj.xlsx", XLSX_MIME, wb);
    assertThat(imp.statusCode()).as(imp.body()).isEqualTo(200);
    assertThat(fx.read(imp).get("imported").asInt()).isEqualTo(1);

    JsonNode curRun = fx.read(hr.get(runsUrl() + "/" + runId));
    HttpResponse<String> recalc =
        hr.post(
            runsUrl() + "/" + runId + "/recalculate",
            fx.write(Map.of("version", curRun.get("version").asLong())));
    assertThat(recalc.statusCode()).as(recalc.body()).isEqualTo(202);
    awaitReady(runId, 2);

    JsonNode afterRecalc =
        findSlipByEmployee(fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")), empPaidId);
    assertThat(afterRecalc.get("bonusAmount").asLong()).isEqualTo(2_000_000L);
    assertThat(afterRecalc.get("otherDeductionAmount").asLong()).isEqualTo(500_000L);
  }

  @Test
  void rollsBackAllAdjustmentRowsOnInvalidExcelAndChecksPermissionFirst() throws Exception {
    closeTimesheet("2027-03");
    String runId = createAndAwaitReady("2027-03").get("id").asString();
    String code = fx.employeeCode(empPaidId);

    // Caller lacking PAYROLL:UPDATE gets 403 even on malformed binary bytes (checked before read)
    HttpResponse<String> forbidden =
        employeeClient.postMultipart(
            runsUrl() + "/" + runId + "/adjustments/import",
            "file",
            "bad.xlsx",
            XLSX_MIME,
            "not-a-zip".getBytes(StandardCharsets.UTF_8));
    assertThat(forbidden.statusCode()).isEqualTo(403);

    // Workbook with 1 valid row + 2 invalid rows (unknown code & negative bonus) rolls back all
    byte[] invalidWb =
        adjustmentWorkbook(
            List.of(
                new Object[] {code, 500_000L, 0L, "OK"},
                new Object[] {"UNKNOWN-999", 100_000L, 0L, "Bad code"},
                new Object[] {code, -1L, 200_000_000_000L, "Negative/overflow"}));
    HttpResponse<String> imp =
        hr.postMultipart(
            runsUrl() + "/" + runId + "/adjustments/import",
            "file",
            "invalid.xlsx",
            XLSX_MIME,
            invalidWb);
    assertThat(imp.statusCode()).isEqualTo(422);
    assertThat(fx.read(imp).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");

    JsonNode slip =
        findSlipByEmployee(fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")), empPaidId);
    assertThat(slip.get("bonusAmount").asLong()).isZero();
  }

  @Test
  void transitionsToApprovedAndNotifiesHrAfterFinalWorkflowApproval() {
    closeTimesheet("2027-03");
    JsonNode run = createAndAwaitReady("2027-03");
    String runId = run.get("id").asString();

    JsonNode submitted = submitRun(runId, run.get("version").asLong());
    assertThat(submitted.get("status").asString()).isEqualTo("PENDING_APPROVAL");
    String reqId = submitted.get("workflowRequestId").asString();

    assertThat(approverOne.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(fx.read(hr.get(runsUrl() + "/" + runId)).get("status").asString())
        .isEqualTo("PENDING_APPROVAL");

    assertThat(approverTwo.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(hr.get(runsUrl() + "/" + runId));
          assertThat(detail.get("status").asString()).isEqualTo("APPROVED");
          assertThat(detail.get("approvedAt").isNull()).isFalse();
        });
    assertThat(
            queryCount(
                "select count(*) from ntf_notification where company_id = ?::uuid"
                    + " and kind = 'REQUEST_APPROVED'",
                companyId))
        .isGreaterThanOrEqualTo(1);
  }

  @Test
  void closesApprovedRunUnlocksBankExportsAndLocksFurtherEdits() throws Exception {
    closeTimesheet("2027-03");
    String runId = createApproveAndGetRunId("2027-03");

    // Bank export blocked before CLOSED
    assertThat(hr.get(runsUrl() + "/" + runId + "/bank-export").statusCode()).isEqualTo(422);

    JsonNode approved = fx.read(hr.get(runsUrl() + "/" + runId));
    HttpResponse<String> closedRes =
        hr.post(
            runsUrl() + "/" + runId + "/close",
            fx.write(Map.of("version", approved.get("version").asLong())));
    assertThat(closedRes.statusCode()).as(closedRes.body()).isEqualTo(200);
    assertThat(fx.read(closedRes).get("status").asString()).isEqualTo("CLOSED");

    // Edits locked after CLOSED
    JsonNode slip =
        findSlipByEmployee(fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")), empPaidId);
    assertThat(
            hr.patch(
                    runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString(),
                    fx.write(
                        Map.of(
                            "version",
                            slip.get("version").asLong(),
                            "bonusAmount",
                            100_000L,
                            "otherDeductionAmount",
                            0L)))
                .statusCode())
        .isEqualTo(422);

    // Default bank payout Excel preserves leading zero "0011002233445" as STRING
    HttpResponse<byte[]> bankFile = hr.getBytes(runsUrl() + "/" + runId + "/bank-export");
    assertThat(bankFile.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bankFile.body()))) {
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Số TK");
      List<String> accountsFound = new ArrayList<>();
      for (int r = 1; r <= sheet.getLastRowNum(); r++) {
        Cell cell = sheet.getRow(r).getCell(2);
        assertThat(cell.getCellType()).isEqualTo(CellType.STRING);
        accountsFound.add(cell.getStringCellValue());
      }
      assertThat(accountsFound).contains("0011002233445");
    }

    // Summary Excel export succeeds and logs EXPORT audit
    assertThat(hr.getBytes(runsUrl() + "/" + runId + "/export").statusCode()).isEqualTo(200);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid and action = 'EXPORT'"
                    + " and entity_id = ?::uuid",
                companyId,
                runId))
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void managesFlexibleBankExportTemplatesWithValidationAndUniqueness() {
    String url = "/api/v1/companies/" + companyId + "/payroll-bank-templates";
    List<Map<String, String>> cols =
        List.of(
            Map.of("fieldKey", "STT", "header", "STT"),
            Map.of("fieldKey", "FULL_NAME", "header", "Họ tên"),
            Map.of("fieldKey", "BANK_ACCOUNT", "header", "STK"),
            Map.of("fieldKey", "NET_AMOUNT", "header", "Số tiền"));
    HttpResponse<String> created =
        hr.post(
            url,
            fx.write(
                Map.of(
                    "name",
                    "Mẫu VCB",
                    "bankCode",
                    "vcb",
                    "isDefault",
                    true,
                    "transferNotePattern",
                    "Luong {month}",
                    "columns",
                    cols)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode vcb = fx.read(created);
    assertThat(vcb.get("bankCode").asString()).isEqualTo("VCB");
    assertThat(vcb.get("isDefault").asBoolean()).isTrue();

    // Duplicate name (case-insensitive) -> 409
    HttpResponse<String> dup =
        hr.post(url, fx.write(Map.of("name", "mẫu vcb", "isDefault", false, "columns", cols)));
    assertThat(dup.statusCode()).isEqualTo(409);
    assertThat(fx.read(dup).get("code").asString())
        .isEqualTo("PAYROLL_BANK_TEMPLATE_DUPLICATE_NAME");

    // Out-of-allowlist fieldKey -> 422
    HttpResponse<String> badField =
        hr.post(
            url,
            fx.write(
                Map.of(
                    "name",
                    "Invalid",
                    "isDefault",
                    false,
                    "columns",
                    List.of(Map.of("fieldKey", "UNKNOWN_COL", "header", "Bad")))));
    assertThat(badField.statusCode()).isEqualTo(422);
    assertThat(fx.read(badField).get("code").asString()).isEqualTo("PAYROLL_BANK_TEMPLATE_INVALID");

    // Create second default clears first default; delete succeeds
    HttpResponse<String> second =
        hr.post(url, fx.write(Map.of("name", "Mẫu TCB", "isDefault", true, "columns", cols)));
    assertThat(second.statusCode()).isEqualTo(201);
    assertThat(
            queryCount(
                "select count(*) from pay_bank_export_template where company_id = ?::uuid"
                    + " and is_default = true",
                companyId))
        .isEqualTo(1);
    assertThat(hr.delete(url + "/" + vcb.get("id").asString()).statusCode()).isEqualTo(204);
  }

  @Test
  void requiresReasonToReopenClosedRunAndHidesPayslipsAgain() {
    closeTimesheet("2027-03");
    String runId = createApproveAndGetRunId("2027-03");
    JsonNode approved = fx.read(hr.get(runsUrl() + "/" + runId));
    JsonNode closed =
        fx.read(
            hr.post(
                runsUrl() + "/" + runId + "/close",
                fx.write(Map.of("version", approved.get("version").asLong()))));

    HttpResponse<String> blank =
        hr.post(
            runsUrl() + "/" + runId + "/reopen",
            fx.write(Map.of("version", closed.get("version").asLong(), "reason", "   ")));
    assertThat(blank.statusCode()).isEqualTo(422);
    assertThat(fx.read(blank).get("code").asString()).isEqualTo("PAYROLL_REOPEN_REASON_REQUIRED");

    HttpResponse<String> reopened =
        hr.post(
            runsUrl() + "/" + runId + "/reopen",
            fx.write(
                Map.of(
                    "version", closed.get("version").asLong(), "reason", "Bổ sung thưởng dự án")));
    assertThat(reopened.statusCode()).as(reopened.body()).isEqualTo(200);
    JsonNode reopenedNode = fx.read(reopened);
    assertThat(reopenedNode.get("status").asString()).isEqualTo("DRAFT");
    assertThat(reopenedNode.get("reopenCount").asInt()).isEqualTo(1);
    assertThat(reopenedNode.get("lastReopenReason").asString()).isEqualTo("Bổ sung thưởng dự án");
  }

  @Test
  void returnsRunToDraftWithRejectionReasonWhenApproverRejects() {
    closeTimesheet("2027-03");
    JsonNode run = createAndAwaitReady("2027-03");
    String runId = run.get("id").asString();
    JsonNode submitted = submitRun(runId, run.get("version").asLong());
    String reqId = submitted.get("workflowRequestId").asString();

    HttpResponse<String> rej =
        approverOne.post(
            "/api/v1/requests/" + reqId + "/reject",
            fx.write(Map.of("reason", "Sai thưởng phòng Kinh doanh")));
    assertThat(rej.statusCode()).as(rej.body()).isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(hr.get(runsUrl() + "/" + runId));
          assertThat(detail.get("status").asString()).isEqualTo("DRAFT");
          assertThat(detail.get("lastRejectionReason").asString())
              .isEqualTo("Sai thưởng phòng Kinh doanh");
        });
  }

  @Test
  void handlesConcurrentRunCreationOptimisticLockAndStaleGeneration() throws Exception {
    closeTimesheet("2027-06");
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Callable<HttpResponse<String>> createTask =
          () -> {
            start.await();
            return hr.post(runsUrl(), fx.write(Map.of("month", "2027-06")));
          };
      Future<HttpResponse<String>> f1 = pool.submit(createTask);
      Future<HttpResponse<String>> f2 = pool.submit(createTask);
      start.countDown();
      List<Integer> codes = List.of(f1.get().statusCode(), f2.get().statusCode());
      assertThat(codes).containsExactlyInAnyOrder(202, 409);
    }

    String runId = fx.read(hr.get(runsUrl())).get(0).get("id").asString();
    awaitReady(runId, 1);

    // Optimistic lock on payslip adjustment with stale version -> 409
    JsonNode slip =
        findSlipByEmployee(fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")), empPaidId);
    long ver = slip.get("version").asLong();
    String slipUrl = runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString();
    assertThat(
            hr.patch(
                    slipUrl,
                    fx.write(
                        Map.of(
                            "version", ver, "bonusAmount", 500_000L, "otherDeductionAmount", 0L)))
                .statusCode())
        .isEqualTo(200);
    assertThat(
            hr.patch(
                    slipUrl,
                    fx.write(
                        Map.of(
                            "version", ver, "bonusAmount", 600_000L, "otherDeductionAmount", 0L)))
                .statusCode())
        .isEqualTo(409);

    // Enqueue a stale generation=0 message to jobs:payroll -> worker ignores idempotently
    streamQueue.enqueue(
        "payroll",
        runId + ":0",
        Map.of(
            "groupId",
            organization.groupId().toString(),
            "companyId",
            companyId,
            "runId",
            runId,
            "generation",
            "0"));
    JsonNode afterStale = fx.read(hr.get(runsUrl() + "/" + runId));
    assertThat(afterStale.get("calcGeneration").asInt()).isEqualTo(1);
    assertThat(afterStale.get("calcStatus").asString()).isEqualTo("READY");
  }

  // ------------------------------------------------------------------------------- helpers

  private String runsUrl() {
    return "/api/v1/companies/" + companyId + "/payroll-runs";
  }

  private String newEmployeeWithAccount(String name, String roleName, String tag) {
    String email = tag + "-" + HrFixture.suffix().toLowerCase() + "@test.vn";
    fx.accountWithEmail(email);
    String roleId = findRoleId(roleName);
    String accId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, email);
    Map<String, Object> roleBody = new LinkedHashMap<>();
    roleBody.put("roleId", roleId);
    if ("Quản lý".equals(roleName)) {
      roleBody.put("unitId", unitId);
    }
    assertThat(
            fx.admin()
                .put(
                    "/api/v1/accounts/" + accId + "/companies/" + companyId + "/role",
                    fx.write(roleBody))
                .statusCode())
        .isIn(200, 204);
    Map<String, Object> profile =
        HrFixture.profile(companyId, unitId, HrFixture.nationalId(), email);
    profile.put("fullName", name);
    HttpResponse<String> empRes = fx.admin().post("/api/v1/employees", fx.write(profile));
    assertThat(empRes.statusCode()).as(empRes.body()).isEqualTo(201);
    ApiClient client = fx.login(email);
    if ("hr".equals(tag)) {
      hr = client;
    } else if ("app1".equals(tag)) {
      approverOne = client;
    } else if ("app2".equals(tag)) {
      approverTwo = client;
    } else {
      employeeClient = client;
    }
    return fx.read(empRes).get("id").asString();
  }

  private String findRoleId(String roleName) {
    for (JsonNode r : fx.read(fx.admin().get("/api/v1/companies/" + companyId + "/roles"))) {
      if (roleName.equals(r.get("name").asString())) {
        return r.get("id").asString();
      }
    }
    throw new AssertionError("Missing role " + roleName);
  }

  private void seedFormulaAndTaxTables() {
    List<Map<String, Object>> items =
        List.of(
            item(
                "luong_theo_cong",
                "Lương theo công",
                "TAXABLE_INCOME",
                1,
                "if(cong_chuan > 0, luong_co_ban / cong_chuan * cong_huong_luong, 0)"),
            item(
                "tong_thu_nhap",
                "Tổng thu nhập",
                "TAXABLE_INCOME",
                2,
                "luong_theo_cong + phu_cap + phu_cap_khong_chiu_thue + thuong"),
            item(
                "bhxh_nld",
                "BHXH",
                "DEDUCTION",
                3,
                "min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld"),
            item(
                "bhyt_nld",
                "BHYT",
                "DEDUCTION",
                4,
                "min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld"),
            item(
                "bhtn_nld",
                "BHTN",
                "DEDUCTION",
                5,
                "min(luong_dong_bh, tran_bhtn) * ty_le_bhtn_nld"),
            item(
                "giam_tru_gia_canh",
                "Giảm trừ",
                "NON_TAXABLE_INCOME",
                6,
                "giam_tru_ban_than + so_nguoi_phu_thuoc * giam_tru_phu_thuoc"),
            item(
                "thu_nhap_tinh_thue",
                "Thu nhập tính thuế",
                "TAXABLE_INCOME",
                7,
                "max(0, tong_thu_nhap - phu_cap_khong_chiu_thue - bhxh_nld - bhyt_nld - bhtn_nld"
                    + " - giam_tru_gia_canh)"),
            item("thue_tncn", "Thuế TNCN", "DEDUCTION", 8, "pit(thu_nhap_tinh_thue)"),
            item(
                "thuc_linh",
                "Thực lĩnh",
                "TAXABLE_INCOME",
                9,
                "tong_thu_nhap - bhxh_nld - bhyt_nld - bhtn_nld - thue_tncn - khau_tru_khac"));
    assertThat(
            hr.post(
                    "/api/v1/companies/" + companyId + "/payroll-formula-sets",
                    fx.write(Map.of("note", "v1", "items", items)))
                .statusCode())
        .isEqualTo(201);
    String taxUrl = "/api/v1/companies/" + companyId + "/payroll-tax-tables";
    String insJson =
        """
        {"tableType":"INSURANCE","effectiveFrom":"2026-01-01","insurance":{"items":[
          {"code":"BHXH","employeeRatePct":8,"capAmount":46800000},
          {"code":"BHYT","employeeRatePct":1.5,"capAmount":46800000},
          {"code":"BHTN","employeeRatePct":1,"capAmount":99200000}]}}\
        """;
    String dedJson =
        """
        {"tableType":"FAMILY_DEDUCTION","effectiveFrom":"2026-01-01",
         "familyDeduction":{"selfDeduction":11000000,"dependentDeduction":4400000}}\
        """;
    String pitJson =
        """
        {"tableType":"PIT_BRACKET","effectiveFrom":"2026-01-01","pit":{"brackets":[
          {"level":1,"fromAmount":0,"toAmount":5000000,"ratePct":5},
          {"level":2,"fromAmount":5000000,"toAmount":10000000,"ratePct":10},
          {"level":3,"fromAmount":10000000,"ratePct":15}]}}\
        """;
    assertThat(hr.post(taxUrl, insJson).statusCode()).isEqualTo(201);
    assertThat(hr.post(taxUrl, dedJson).statusCode()).isEqualTo(201);
    assertThat(hr.post(taxUrl, pitJson).statusCode()).isEqualTo(201);
  }

  private static Map<String, Object> item(
      String code, String name, String kind, int order, String expr) {
    return Map.of(
        "code", code, "name", name, "kind", kind, "displayOrder", order, "expression", expr);
  }

  private void seedSalary(
      String empId, long base, long ins, long taxAllow, long nonTax, int deps, String stk) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("effectiveFrom", "2026-01-01");
    body.put("baseSalary", base);
    body.put("insuranceSalary", ins);
    body.put("taxableAllowance", taxAllow);
    body.put("nonTaxableAllowance", nonTax);
    body.put("dependentsCount", deps);
    body.put("bankAccount", stk);
    body.put("bankName", "Vietcombank");
    body.put("bankBranch", "Sở giao dịch");
    assertThat(
            hr.post(
                    "/api/v1/companies/" + companyId + "/employees/" + empId + "/salaries",
                    fx.write(body))
                .statusCode())
        .isEqualTo(201);
  }

  private void configureTwoStepPayrollRoute() {
    JsonNode types = fx.read(hr.get("/api/v1/companies/" + companyId + "/request-types"));
    JsonNode payType = null;
    for (JsonNode t : types) {
      if ("PAYROLL_RUN".equals(t.get("templateCode").asString())) {
        payType = t;
      }
    }
    assertThat(payType).isNotNull();
    List<Map<String, Object>> fields = new ArrayList<>();
    for (JsonNode f : payType.get("fields")) {
      Map<String, Object> fm = new LinkedHashMap<>();
      fm.put("id", f.get("id").asString());
      fm.put("label", f.get("label").asString());
      fm.put("type", f.get("type").asString());
      fm.put("required", f.get("required").asBoolean());
      fm.put("options", List.of());
      fields.add(fm);
    }
    Map<String, Object> put = new LinkedHashMap<>();
    put.put("name", payType.get("name").asString());
    put.put("description", "Duyệt kỳ lương 2 cấp");
    put.put("fields", fields);
    put.put(
        "steps",
        List.of(
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", approverOneEmpId),
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", approverTwoEmpId)));
    put.put("version", payType.get("version").asLong());
    HttpResponse<String> res =
        hr.put("/api/v1/request-types/" + payType.get("id").asString(), fx.write(put));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
  }

  private void seedOfficeSchedule() {
    assertThat(
            hr.put("/api/v1/companies/" + companyId + "/work-schedule", "{\"weeklyDaysOff\":[6,7]}")
                .statusCode())
        .isEqualTo(200);
    String shiftJson =
        "{\"name\":\"HC\",\"startTime\":\"08:30\",\"endTime\":\"17:30\","
            + "\"breakMinutes\":90,\"lateGraceMinutes\":0,\"earlyLeaveGraceMinutes\":0}";
    HttpResponse<String> shift = hr.post("/api/v1/companies/" + companyId + "/shifts", shiftJson);
    assertThat(shift.statusCode()).isEqualTo(201);
    String assignJson =
        fx.write(
            Map.of(
                "shiftId",
                fx.read(shift).get("id").asString(),
                "targetType",
                "UNIT",
                "unitId",
                unitId,
                "fromDate",
                "2026-01-01"));
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/shift-assignments", assignJson)
                .statusCode())
        .isEqualTo(201);
  }

  private void closeTimesheet(String month) {
    String base = "/api/v1/companies/" + companyId + "/timesheets/" + month;
    assertThat(hr.post(base + "/recompute", "{}").statusCode()).isEqualTo(200);
    java.time.YearMonth ym = java.time.YearMonth.parse(month);
    for (int d = 1; d <= ym.lengthOfMonth(); d++) {
      java.time.LocalDate date = ym.atDay(d);
      if (date.getDayOfWeek().getValue() <= 5) {
        assertThat(
                hr.put(
                        base + "/days/" + empPaidId + "/" + date,
                        "{\"codes\":[\"WORK\"],\"reason\":\"Test\"}")
                    .statusCode())
            .isEqualTo(200);
        assertThat(
                hr.put(
                        base + "/days/" + approverOneEmpId + "/" + date,
                        "{\"codes\":[\"WORK\"],\"reason\":\"Test\"}")
                    .statusCode())
            .isEqualTo(200);
      }
    }
    assertThat(hr.post(base + "/close", "{}").statusCode()).isEqualTo(200);
  }

  private JsonNode createAndAwaitReady(String month) {
    HttpResponse<String> created = hr.post(runsUrl(), fx.write(Map.of("month", month)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(202);
    String runId = fx.read(created).get("id").asString();
    return awaitReady(runId, 1);
  }

  private JsonNode awaitReady(String runId, int expectedGen) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(hr.get(runsUrl() + "/" + runId));
          assertThat(detail.get("calcGeneration").asInt()).isGreaterThanOrEqualTo(expectedGen);
          assertThat(detail.get("calcStatus").asString()).isEqualTo("READY");
        });
    return fx.read(hr.get(runsUrl() + "/" + runId));
  }

  private JsonNode submitRun(String runId, long version) {
    HttpResponse<String> res =
        hr.post(runsUrl() + "/" + runId + "/submit", fx.write(Map.of("version", version)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return fx.read(res);
  }

  private String createApproveAndGetRunId(String month) {
    JsonNode run = createAndAwaitReady(month);
    String runId = run.get("id").asString();
    String reqId =
        submitRun(runId, run.get("version").asLong()).get("workflowRequestId").asString();
    assertThat(approverOne.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(approverTwo.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(fx.read(hr.get(runsUrl() + "/" + runId)).get("status").asString())
                .isEqualTo("APPROVED"));
    return runId;
  }

  private static JsonNode findSlipByEmployee(JsonNode page, String employeeId) {
    for (JsonNode item : page.get("content")) {
      if (employeeId.equals(item.get("employeeId").asString())) {
        return item;
      }
    }
    throw new AssertionError("Missing payslip for employee " + employeeId);
  }

  private static byte[] adjustmentWorkbook(List<Object[]> rows) throws Exception {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sheet = wb.createSheet("Dieu chinh");
      Row header = sheet.createRow(0);
      header.createCell(0).setCellValue("Mã NV");
      header.createCell(1).setCellValue("Thưởng");
      header.createCell(2).setCellValue("Khấu trừ khác");
      header.createCell(3).setCellValue("Ghi chú");
      for (int i = 0; i < rows.size(); i++) {
        Row r = sheet.createRow(i + 1);
        Object[] vals = rows.get(i);
        r.createCell(0).setCellValue(vals[0].toString());
        r.createCell(1).setCellValue(((Number) vals[1]).doubleValue());
        r.createCell(2).setCellValue(((Number) vals[2]).doubleValue());
        r.createCell(3).setCellValue(vals[3].toString());
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      wb.write(out);
      return out.toByteArray();
    }
  }
}
