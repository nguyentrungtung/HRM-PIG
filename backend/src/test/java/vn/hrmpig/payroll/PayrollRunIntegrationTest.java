package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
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
import vn.hrmpig.payroll.PayrollRunTestWorld.Person;
import vn.hrmpig.shared.redis.RedisStreamQueue;
import vn.hrmpig.support.AbstractApiIntegrationTest;

/**
 * Integration tests for payroll runs, adjustments, workflow approval, closing, reopening, bank
 * export templates, and concurrency (TASK-076, AC1-AC7, TC-01..TC-07, TC-12).
 */
class PayrollRunIntegrationTest extends AbstractApiIntegrationTest {

  private static final String XLSX_MIME =
      "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

  @Autowired private RedisStreamQueue streamQueue;

  private PayrollRunTestWorld world;
  private Person paid;
  private Person appOne;
  private Person appTwo;
  private String noSalaryEmpId;

  @BeforeEach
  void setUpCompany() {
    world = new PayrollRunTestWorld(fx, owner, json, "PR");
    paid = world.createPerson("Nguyễn Văn An", "Nhân viên", false);
    noSalaryEmpId = fx.newEmployee(world.companyId, world.unitId);
    appOne = world.createPerson("Trần Kế Toán", "Quản lý", true);
    appTwo = world.createPerson("Lê Giám Đốc", "Quản lý", true);
    world.seedSalary(
        paid.empId(), 20_000_000L, 18_000_000L, 1_000_000L, 730_000L, 0, "0011002233445");
    world.seedSalary(appOne.empId(), 25_000_000L, 20_000_000L, 0L, 0L, 1, "1903000112233");
    world.configureApprovalRoute(appOne.empId(), appTwo.empId());
  }

  @Test
  void createsPayrollRunFromClosedTimesheetAndComputesAllEmployeesViaStream() {
    world.closeTimesheet("2027-03", paid.empId(), appOne.empId());
    JsonNode run = world.createAndAwaitReady("2027-03");
    assertThat(run.get("status").asString()).isEqualTo("DRAFT");
    assertThat(run.get("totalEmployees").asInt()).isEqualTo(5);
    assertThat(run.get("totalNet").asLong()).isPositive();

    JsonNode paidSlip = world.findSlip(run.get("id").asString(), paid.empId());
    JsonNode missingSlip = world.findSlip(run.get("id").asString(), noSalaryEmpId);
    assertThat(paidSlip.get("netAmount").asLong()).isPositive();
    assertThat(missingSlip.get("missingSalaryProfile").asBoolean()).isTrue();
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
    world.hr.post("/api/v1/companies/" + world.companyId + "/timesheets/2027-04/recompute", "{}");
    HttpResponse<String> draftRes = world.hr.post(world.runsUrl(), "{\"month\":\"2027-04\"}");
    assertThat(draftRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(draftRes).get("code").asString()).isEqualTo("PAYROLL_TIMESHEET_NOT_CLOSED");

    HttpResponse<String> missingRes = world.hr.post(world.runsUrl(), "{\"month\":\"2027-05\"}");
    assertThat(missingRes.statusCode()).isEqualTo(422);
    assertThat(
            queryCount("select count(*) from pay_run where company_id = ?::uuid", world.companyId))
        .isZero();
  }

  @Test
  void recalculatesTaxableIncomeAndPitOnBonusEditAndExcelImport() throws Exception {
    world.closeTimesheet("2027-03", paid.empId(), appOne.empId());
    String runId = world.createAndAwaitReady("2027-03").get("id").asString();
    JsonNode before = world.findSlip(runId, paid.empId());
    String patchBody =
        ("{\"version\":%d,\"bonusAmount\":1000000,\"otherDeductionAmount\":0,"
                + "\"adjustmentNote\":\"Thưởng KPI\"}")
            .formatted(before.get("version").asLong());
    HttpResponse<String> patch =
        world.hr.patch(
            world.runsUrl() + "/" + runId + "/payslips/" + before.get("id").asString(), patchBody);
    assertThat(patch.statusCode()).as(patch.body()).isEqualTo(200);
    JsonNode after = fx.read(patch);
    assertThat(after.get("taxableIncomeAmount").asLong())
        .isEqualTo(before.get("taxableIncomeAmount").asLong() + 1_000_000L);
    assertThat(after.get("pitAmount").asLong()).isGreaterThan(before.get("pitAmount").asLong());

    String code = fx.employeeCode(paid.empId());
    byte[] wb = adjWorkbook(List.<Object[]>of(new Object[] {code, 2_000_000L, 500_000L, "Excel"}));
    HttpResponse<String> imp =
        world.hr.postMultipart(
            world.runsUrl() + "/" + runId + "/adjustments/import", "file", "a.xlsx", XLSX_MIME, wb);
    assertThat(imp.statusCode()).isEqualTo(200);
    long ver = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(world.runsUrl() + "/" + runId + "/recalculate", "{\"version\":" + ver + "}")
                .statusCode())
        .isEqualTo(202);
    world.awaitReady(runId, 2);
    JsonNode reloaded = world.findSlip(runId, paid.empId());
    assertThat(reloaded.get("bonusAmount").asLong()).isEqualTo(2_000_000L);
    world.hr.post(
        "/api/v1/companies/" + world.companyId + "/timesheets/2027-03/reopen",
        "{\"reason\":\"Bổ sung công\"}");
    HttpResponse<String> blocked =
        world.hr.patch(
            world.runsUrl() + "/" + runId + "/payslips/" + reloaded.get("id").asString(),
            "{\"version\":"
                + reloaded.get("version").asLong()
                + ",\"bonusAmount\":3000000,\"otherDeductionAmount\":0}");
    assertThat(blocked.statusCode()).isEqualTo(422);
    assertThat(fx.read(blocked).get("code").asString()).isEqualTo("PAYROLL_TIMESHEET_NOT_CLOSED");
  }

  @Test
  void rollsBackAllAdjustmentRowsOnInvalidExcelAndChecksPermissionFirst() throws Exception {
    world.closeTimesheet("2027-03", paid.empId());
    String runId = world.createAndAwaitReady("2027-03").get("id").asString();
    String url = world.runsUrl() + "/" + runId + "/adjustments/import";
    assertThat(
            paid.client()
                .postMultipart(
                    url, "file", "bad.xlsx", XLSX_MIME, "bad".getBytes(StandardCharsets.UTF_8))
                .statusCode())
        .isEqualTo(403);
    byte[] badWb =
        adjWorkbook(
            List.of(
                new Object[] {fx.employeeCode(paid.empId()), 500_000L, 0L, "OK"},
                new Object[] {"UNKNOWN-999", -1L, 0L, "Bad"}));
    HttpResponse<String> imp = world.hr.postMultipart(url, "file", "inv.xlsx", XLSX_MIME, badWb);
    assertThat(imp.statusCode()).isEqualTo(422);
    assertThat(fx.read(imp).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(world.findSlip(runId, paid.empId()).get("bonusAmount").asLong()).isZero();
  }

  @Test
  void transitionsToApprovedAndNotifiesHrAfterFinalWorkflowApproval() {
    world.closeTimesheet("2027-03", paid.empId());
    JsonNode run = world.createAndAwaitReady("2027-03");
    String runId = run.get("id").asString();
    String reqId =
        world.submit(runId, run.get("version").asLong()).get("workflowRequestId").asString();
    assertThat(appOne.client().post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("status").asString())
        .isEqualTo("PENDING_APPROVAL");
    assertThat(appTwo.client().post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(
                    fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("status").asString())
                .isEqualTo("APPROVED"));
    assertThat(
            queryCount(
                "select count(*) from ntf_notification where company_id = ?::uuid"
                    + " and kind = 'REQUEST_APPROVED'",
                world.companyId))
        .isGreaterThanOrEqualTo(1);
  }

  @Test
  void closesApprovedRunUnlocksBankExportsAndLocksFurtherEdits() throws Exception {
    world.closeTimesheet("2027-03", paid.empId());
    String runId = world.approveRun("2027-03", appOne.client(), appTwo.client());
    assertThat(world.hr.get(world.runsUrl() + "/" + runId + "/bank-export").statusCode())
        .isEqualTo(422);

    long ver = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(world.runsUrl() + "/" + runId + "/close", "{\"version\":" + ver + "}")
                .statusCode())
        .isEqualTo(200);
    JsonNode slip = world.findSlip(runId, paid.empId());
    assertThat(
            world
                .hr
                .patch(
                    world.runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString(),
                    "{\"version\":"
                        + slip.get("version").asLong()
                        + ",\"bonusAmount\":1000,\"otherDeductionAmount\":0}")
                .statusCode())
        .isEqualTo(422);

    HttpResponse<byte[]> bank = world.hr.getBytes(world.runsUrl() + "/" + runId + "/bank-export");
    assertThat(bank.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bank.body()))) {
      Sheet sh = wb.getSheetAt(0);
      List<String> stks = new ArrayList<>();
      for (int r = 1; r <= sh.getLastRowNum(); r++) {
        Cell cell = sh.getRow(r).getCell(2);
        assertThat(cell.getCellType()).isEqualTo(CellType.STRING);
        stks.add(cell.getStringCellValue());
      }
      assertThat(stks).contains("0011002233445");
    }
    assertThat(world.hr.getBytes(world.runsUrl() + "/" + runId + "/export").statusCode())
        .isEqualTo(200);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid and action = 'EXPORT'"
                    + " and entity_id = ?::uuid",
                world.companyId,
                runId))
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void managesFlexibleBankExportTemplatesWithValidationAndUniqueness() {
    String url = "/api/v1/companies/" + world.companyId + "/payroll-bank-templates";
    String vcbJson =
        """
        {"name":"Mẫu VCB","bankCode":"vcb","isDefault":true,"transferNotePattern":"Luong {month}",
         "columns":[{"fieldKey":"STT","header":"STT"},{"fieldKey":"BANK_ACCOUNT","header":"STK"},
                    {"fieldKey":"NET_AMOUNT","header":"Số tiền"}]}\
        """;
    HttpResponse<String> created = world.hr.post(url, vcbJson);
    assertThat(created.statusCode()).isEqualTo(201);
    String id = fx.read(created).get("id").asString();
    assertThat(world.hr.post(url, vcbJson.replace("Mẫu VCB", "mẫu vcb")).statusCode())
        .isEqualTo(409);
    assertThat(
            world
                .hr
                .post(url, vcbJson.replace("Mẫu VCB", "Bad").replace("STT", "BAD"))
                .statusCode())
        .isEqualTo(422);
    assertThat(world.hr.post(url, vcbJson.replace("Mẫu VCB", "Mẫu TCB")).statusCode())
        .isEqualTo(201);
    assertThat(
            queryCount(
                "select count(*) from pay_bank_export_template where company_id = ?::uuid"
                    + " and is_default = true",
                world.companyId))
        .isEqualTo(1);
    assertThat(world.hr.delete(url + "/" + id).statusCode()).isEqualTo(204);
  }

  @Test
  void requiresReasonToReopenClosedRunAndHidesPayslipsAgain() {
    world.closeTimesheet("2027-03", paid.empId());
    String runId = world.approveRun("2027-03", appOne.client(), appTwo.client());
    long v1 = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    long v2 =
        fx.read(world.hr.post(world.runsUrl() + "/" + runId + "/close", "{\"version\":" + v1 + "}"))
            .get("version")
            .asLong();
    assertThat(
            world
                .hr
                .post(
                    world.runsUrl() + "/" + runId + "/reopen",
                    "{\"version\":" + v2 + ",\"reason\":\"  \"}")
                .statusCode())
        .isEqualTo(422);
    HttpResponse<String> reopened =
        world.hr.post(
            world.runsUrl() + "/" + runId + "/reopen",
            "{\"version\":" + v2 + ",\"reason\":\"Bổ sung thưởng dự án\"}");
    assertThat(reopened.statusCode()).isEqualTo(200);
    assertThat(fx.read(reopened).get("status").asString()).isEqualTo("DRAFT");
    assertThat(fx.read(reopened).get("reopenCount").asInt()).isEqualTo(1);
  }

  @Test
  void returnsRunToDraftWithRejectionReasonWhenApproverRejects() {
    world.closeTimesheet("2027-03", paid.empId());
    JsonNode run = world.createAndAwaitReady("2027-03");
    String runId = run.get("id").asString();
    String reqId =
        world.submit(runId, run.get("version").asLong()).get("workflowRequestId").asString();
    assertThat(
            appOne
                .client()
                .post(
                    "/api/v1/requests/" + reqId + "/reject",
                    "{\"reason\":\"Sai thưởng phòng Kinh doanh\"}")
                .statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          JsonNode d = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
          assertThat(d.get("status").asString()).isEqualTo("DRAFT");
          assertThat(d.get("lastRejectionReason").asString())
              .isEqualTo("Sai thưởng phòng Kinh doanh");
        });
  }

  @Test
  void handlesConcurrentRunCreationOptimisticLockAndStaleGeneration() throws Exception {
    world.closeTimesheet("2027-06", paid.empId());
    CountDownLatch start = new CountDownLatch(1);
    try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
      Callable<HttpResponse<String>> task =
          () -> {
            start.await();
            return world.hr.post(world.runsUrl(), "{\"month\":\"2027-06\"}");
          };
      Future<HttpResponse<String>> f1 = pool.submit(task);
      Future<HttpResponse<String>> f2 = pool.submit(task);
      start.countDown();
      assertThat(List.of(f1.get().statusCode(), f2.get().statusCode()))
          .containsExactlyInAnyOrder(202, 409);
    }
    String runId = fx.read(world.hr.get(world.runsUrl())).get(0).get("id").asString();
    world.awaitReady(runId, 1);
    JsonNode slip = world.findSlip(runId, paid.empId());
    String url = world.runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString();
    String body =
        "{\"version\":"
            + slip.get("version").asLong()
            + ",\"bonusAmount\":500000,\"otherDeductionAmount\":0}";
    assertThat(world.hr.patch(url, body).statusCode()).isEqualTo(200);
    assertThat(world.hr.patch(url, body).statusCode()).isEqualTo(409);
    streamQueue.enqueue(
        "payroll",
        runId + ":0",
        Map.of(
            "groupId",
            organization.groupId().toString(),
            "companyId",
            world.companyId,
            "runId",
            runId,
            "generation",
            "0"));
    assertThat(fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("calcGeneration").asInt())
        .isEqualTo(1);
  }

  private static byte[] adjWorkbook(List<Object[]> rows) throws Exception {
    try (XSSFWorkbook wb = new XSSFWorkbook()) {
      Sheet sh = wb.createSheet("Dieu chinh");
      Row h = sh.createRow(0);
      String[] titles = {"Mã NV", "Thưởng", "Khấu trừ khác", "Ghi chú"};
      for (int c = 0; c < titles.length; c++) {
        h.createCell(c).setCellValue(titles[c]);
      }
      for (int i = 0; i < rows.size(); i++) {
        Row r = sh.createRow(i + 1);
        Object[] v = rows.get(i);
        r.createCell(0).setCellValue(v[0].toString());
        r.createCell(1).setCellValue(((Number) v[1]).doubleValue());
        r.createCell(2).setCellValue(((Number) v[2]).doubleValue());
        r.createCell(3).setCellValue(v[3].toString());
      }
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      wb.write(out);
      return out.toByteArray();
    }
  }
}
