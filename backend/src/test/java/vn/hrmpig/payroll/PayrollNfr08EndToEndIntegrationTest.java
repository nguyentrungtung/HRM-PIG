package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.payroll.PayrollRunTestWorld.Person;
import vn.hrmpig.support.AbstractApiIntegrationTest;

/**
 * End-to-end NFR-08 verification through the full payroll pipeline (TASK-079, AC1, TC-02): Redis
 * Streams {@code jobs:payroll} worker → AES-256-GCM DB persistence → HR detail & Excel exports →
 * employee self-service payslip & PDF → close → reopen → recalculate → close.
 */
class PayrollNfr08EndToEndIntegrationTest extends AbstractApiIntegrationTest {

  private static final List<Integer> SELECTED_CASE_INDEXES = List.of(0, 1, 2, 3, 5);

  @Test
  void matchesReferenceCasesEndToEndAcrossWorkerExportsPayslipsAndReopen() throws Exception {
    PayrollRunTestWorld world = new PayrollRunTestWorld(fx, owner, json, "N8", true);
    Person approver = world.createPerson("Lê Giám Đốc", "Quản lý", true);
    world.configureApprovalRoute(approver.empId());

    JsonNode cases = loadCases();
    Map<String, JsonNode> expectedByEmpId = new LinkedHashMap<>();
    Map<String, Person> personByEmpId = new LinkedHashMap<>();
    for (int idx : SELECTED_CASE_INDEXES) {
      JsonNode ref = cases.get(idx);
      Person p = world.createPerson("NV NFR08 #" + (idx + 1), "Nhân viên", false);
      world.seedSalary(
          p.empId(),
          ref.get("baseSalary").asLong(),
          ref.get("insuranceSalary").asLong(),
          ref.get("taxableAllowance").asLong(),
          ref.get("nonTaxableAllowance").asLong(),
          ref.get("dependents").asInt(),
          "001100000000" + idx);
      expectedByEmpId.put(p.empId(), ref);
      personByEmpId.put(p.empId(), p);
    }

    // 2027-04 has exactly 22 Monday..Friday standard workdays matching the reference fixtures.
    world.closeTimesheet("2027-04", expectedByEmpId.keySet().toArray(String[]::new));
    String runId = world.createAndAwaitReady("2027-04").get("id").asString();

    for (Map.Entry<String, JsonNode> entry : expectedByEmpId.entrySet()) {
      long bonus = entry.getValue().get("bonus").asLong();
      long otherDed = entry.getValue().get("otherDeduction").asLong();
      if (bonus > 0 || otherDed > 0) {
        JsonNode slip = world.findSlip(runId, entry.getKey());
        String body =
            ("{\"version\":%d,\"bonusAmount\":%d,\"otherDeductionAmount\":%d,"
                    + "\"adjustmentNote\":\"NFR-08 fixture\"}")
                .formatted(slip.get("version").asLong(), bonus, otherDed);
        assertThat(
                world
                    .hr
                    .patch(
                        world.runsUrl() + "/" + runId + "/payslips/" + slip.get("id").asString(),
                        body)
                    .statusCode())
            .isEqualTo(200);
      }
    }

    verifyAllPayslipsAndTotals(world, runId, expectedByEmpId);

    // Submit -> Approve -> Close
    approveAndClose(world, runId, approver);

    // Verify Excel summary & bank payout totals match expected net/gross/insurance/pit to 1 VND
    verifyExports(world, runId, expectedByEmpId);

    // Verify employee self-service detail + Vietnamese PDF for bracket-7 case (#3)
    String highEarnerId = expectedByEmpId.keySet().stream().skip(3).findFirst().orElseThrow();
    Person highEarner = personByEmpId.get(highEarnerId);
    JsonNode highRef = expectedByEmpId.get(highEarnerId).get("expected");
    JsonNode myList = fx.read(highEarner.client().get("/api/v1/my-payslips"));
    assertThat(myList.size()).isEqualTo(1);
    String mySlipId = myList.get(0).get("id").asString();
    JsonNode myDetail = fx.read(highEarner.client().get("/api/v1/my-payslips/" + mySlipId));
    assertThat(myDetail.get("netAmount").asLong()).isEqualTo(highRef.get("thuc_linh").asLong());
    assertThat(myDetail.get("pitAmount").asLong()).isEqualTo(highRef.get("thue_tncn").asLong());
    HttpResponse<byte[]> pdfRes =
        highEarner.client().getBytes("/api/v1/my-payslips/" + mySlipId + "/pdf");
    assertThat(pdfRes.statusCode()).isEqualTo(200);
    assertThat(new String(pdfRes.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");

    // Reopen -> Recalculate -> Approve -> Close again: values stay 100% exact to 1 VND
    long closedVersion =
        fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(
                    world.runsUrl() + "/" + runId + "/reopen",
                    "{\"version\":" + closedVersion + ",\"reason\":\"Đối chiếu NFR-08 sau chốt\"}")
                .statusCode())
        .isEqualTo(200);
    long reopenedVersion =
        fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(
                    world.runsUrl() + "/" + runId + "/recalculate",
                    "{\"version\":" + reopenedVersion + "}")
                .statusCode())
        .isEqualTo(202);
    world.awaitReady(runId, 2);
    verifyAllPayslipsAndTotals(world, runId, expectedByEmpId);
    approveAndClose(world, runId, approver);
    verifyExports(world, runId, expectedByEmpId);
  }

  private void verifyAllPayslipsAndTotals(
      PayrollRunTestWorld world, String runId, Map<String, JsonNode> expectedByEmpId) {
    long expectedTotalGross = 0L;
    long expectedTotalIns = 0L;
    long expectedTotalPit = 0L;
    long expectedTotalNet = 0L;
    for (Map.Entry<String, JsonNode> entry : expectedByEmpId.entrySet()) {
      JsonNode slipSummary = world.findSlip(runId, entry.getKey());
      JsonNode detail =
          fx.read(
              world.hr.get(
                  world.runsUrl() + "/" + runId + "/payslips/" + slipSummary.get("id").asString()));
      Map<String, Long> actualByCode = new LinkedHashMap<>();
      for (JsonNode item : detail.get("items")) {
        actualByCode.put(item.get("code").asString(), item.get("amount").asLong());
      }
      JsonNode expected = entry.getValue().get("expected");
      String caseName = entry.getValue().get("name").asString();
      expected
          .properties()
          .forEach(kv ->
              assertThat(actualByCode.get(kv.getKey()))
                  .as("E2E case '%s' item '%s'", caseName, kv.getKey())
                  .isEqualTo(kv.getValue().asLong()));
      assertThat(detail.get("netAmount").asLong())
          .as("E2E case '%s' netAmount", caseName)
          .isEqualTo(expected.get("thuc_linh").asLong());
      expectedTotalGross += detail.get("grossAmount").asLong();
      expectedTotalIns += detail.get("insuranceAmount").asLong();
      expectedTotalPit += detail.get("pitAmount").asLong();
      expectedTotalNet += detail.get("netAmount").asLong();
    }
    JsonNode run = fx.read(world.hr.get(world.runsUrl() + "/" + runId));
    assertThat(run.get("totalGross").asLong()).isEqualTo(expectedTotalGross);
    assertThat(run.get("totalInsurance").asLong()).isEqualTo(expectedTotalIns);
    assertThat(run.get("totalPit").asLong()).isEqualTo(expectedTotalPit);
    assertThat(run.get("totalNet").asLong()).isEqualTo(expectedTotalNet);
  }

  private void approveAndClose(PayrollRunTestWorld world, String runId, Person approver) {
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
  }

  private void verifyExports(
      PayrollRunTestWorld world, String runId, Map<String, JsonNode> expectedByEmpId)
      throws Exception {
    long expectedNetSum =
        expectedByEmpId.values().stream()
            .mapToLong(c -> c.get("expected").get("thuc_linh").asLong())
            .sum();
    HttpResponse<byte[]> bankRes =
        world.hr.getBytes(world.runsUrl() + "/" + runId + "/bank-export");
    assertThat(bankRes.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(bankRes.body()))) {
      Sheet sheet = wb.getSheetAt(0);
      long sumNet = 0L;
      for (int r = 1; r <= sheet.getLastRowNum(); r++) {
        Row row = sheet.getRow(r);
        if (row != null && row.getCell(5) != null) {
          sumNet += Math.round(row.getCell(5).getNumericCellValue());
        }
      }
      assertThat(sumNet).isEqualTo(expectedNetSum);
    }

    HttpResponse<byte[]> sumRes = world.hr.getBytes(world.runsUrl() + "/" + runId + "/export");
    assertThat(sumRes.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(sumRes.body()))) {
      Sheet sheet = wb.getSheetAt(0);
      Row totalsRow = sheet.getRow(sheet.getLastRowNum());
      assertThat(Math.round(totalsRow.getCell(13).getNumericCellValue())).isEqualTo(expectedNetSum);
    }
  }

  private JsonNode loadCases() throws Exception {
    try (InputStream in = getClass().getResourceAsStream("/payroll/nfr08-reference-cases.json")) {
      assertThat(in).isNotNull();
      return json.readTree(in).get("cases");
    }
  }
}
