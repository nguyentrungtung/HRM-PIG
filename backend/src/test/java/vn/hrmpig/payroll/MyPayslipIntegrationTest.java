package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.mail.SimpleMailMessage;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.payroll.PayrollRunTestWorld.Person;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;

/**
 * Integration tests for employee self-service payslips, Vietnamese PDF download, AC8-AC10
 * zero-amount email rule, and IDOR / scope / cross-company access controls (TC-08..TC-11).
 */
class MyPayslipIntegrationTest extends AbstractApiIntegrationTest {

  private static final List<Map<String, String>> PAYROLL_VIEW =
      List.of(Map.of("feature", "PAYROLL", "action", "VIEW"));

  private PayrollRunTestWorld world;
  private ApiClient otherHr;
  private ApiClient managerClient;
  private ApiClient unitScopedClient;
  private Person approver;
  private Person staffOne;
  private Person staffTwo;

  @BeforeEach
  void setUpSelfServiceWorld() {
    world = new PayrollRunTestWorld(fx, owner, json, "MP");
    otherHr = fx.userWithRole(fx.newCompany("MQ" + HrFixture.suffix().substring(0, 4)), "HR");
    managerClient = fx.userWithRole(world.companyId, "Quản lý");
    unitScopedClient =
        fx.userWithCustomRole(world.companyId, "UNIT", world.unitId, true, PAYROLL_VIEW);
    approver = world.createPerson("Trần Giám Đốc", "Quản lý", true);
    staffOne = world.createPerson("Nguyễn Văn Đạt", "Nhân viên", false);
    staffTwo = world.createPerson("Lê Thị Bình", "Nhân viên", false);
    world.seedSalary(staffOne.empId(), 22_000_000L, 20_000_000L, 0L, 0L, 0, "0011002233445");
    world.configureApprovalRoute(approver.empId());
  }

  @Test
  void employeeViewsOwnClosedPayslipDetailAndDownloadsVietnamesePdf() throws Exception {
    ClosedRun run = createAndCloseRun("2027-03");
    JsonNode list = fx.read(staffOne.client().get("/api/v1/my-payslips"));
    assertThat(list).hasSize(1);
    String slipId = list.get(0).get("id").asString();
    assertThat(slipId).isEqualTo(run.staffOnePayslipId());

    JsonNode detail = fx.read(staffOne.client().get("/api/v1/my-payslips/" + slipId));
    assertThat(detail.get("employeeName").asString()).isEqualTo("Nguyễn Văn Đạt");
    assertThat(detail.get("netAmount").asLong()).isPositive();
    assertThat(detail.get("items")).isNotEmpty();

    HttpResponse<byte[]> pdfRes =
        staffOne.client().getBytes("/api/v1/my-payslips/" + slipId + "/pdf");
    assertThat(pdfRes.statusCode()).isEqualTo(200);
    assertThat(new String(pdfRes.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    try (PdfReader reader = new PdfReader(pdfRes.body())) {
      assertThat(new PdfTextExtractor(reader).getTextFromPage(1))
          .contains("PHIẾU LƯƠNG THÁNG 03/2027")
          .contains("Nguyễn Văn Đạt")
          .contains("THỰC LĨNH");
    }
    assertThat(
            queryCount(
                "select count(*) from audit_log where entity_id = ?::uuid and action in"
                    + " ('VIEW_SENSITIVE', 'EXPORT')",
                slipId))
        .isGreaterThanOrEqualTo(2);
  }

  @Test
  void hidesUnclosedPayrollRunsFromEmployeePayslips() {
    world.closeTimesheet("2027-04", staffOne.empId());
    String runId = world.createAndAwaitReady("2027-04").get("id").asString();
    String slipId = world.findSlip(runId, staffOne.empId()).get("id").asString();
    assertThat(fx.read(staffOne.client().get("/api/v1/my-payslips"))).isEmpty();
    assertThat(staffOne.client().get("/api/v1/my-payslips/" + slipId).statusCode()).isEqualTo(404);
    assertThat(staffOne.client().getBytes("/api/v1/my-payslips/" + slipId + "/pdf").statusCode())
        .isEqualTo(404);
  }

  @Test
  void sendsPayslipPublishedNotificationAndEmailWithoutAnySalaryAmounts() {
    ClosedRun run = createAndCloseRun("2027-03");
    JsonNode detail =
        fx.read(staffOne.client().get("/api/v1/my-payslips/" + run.staffOnePayslipId()));
    String netPlain = Long.toString(detail.get("netAmount").asLong());
    String grossPlain = Long.toString(detail.get("grossAmount").asLong());

    await()
        .atMost(Duration.ofSeconds(8))
        .untilAsserted(() -> {
          ArgumentCaptor<SimpleMailMessage> cap = ArgumentCaptor.forClass(SimpleMailMessage.class);
          verify(mail, atLeastOnce()).send(cap.capture());
          List<SimpleMailMessage> msgs =
              cap.getAllValues().stream()
                  .filter(m -> m.getTo() != null && List.of(m.getTo()).contains(staffOne.email()))
                  .toList();
          assertThat(msgs).isNotEmpty();
          String text =
              msgs.get(msgs.size() - 1).getSubject() + "\n" + msgs.get(msgs.size() - 1).getText();
          assertThat(text)
              .contains("03/2027")
              .doesNotContain(netPlain)
              .doesNotContain(grossPlain)
              .doesNotContain("22000000");
        });
    String notif =
        owner.queryForObject(
            "select coalesce(title,'') || ' ' || coalesce(body,'') || ' ' || coalesce(link,'')"
                + " from ntf_notification where company_id = ?::uuid and kind = 'PAYSLIP_PUBLISHED'"
                + " limit 1",
            String.class,
            world.companyId);
    assertThat(notif).contains("/my-payslips?month=2027-03").doesNotContain(netPlain);
  }

  @Test
  void blocksIdorMissingSensitivePermissionUnitScopeAndCrossCompany() {
    ClosedRun run = createAndCloseRun("2027-03");
    assertThat(staffTwo.client().get("/api/v1/my-payslips/" + run.staffOnePayslipId()).statusCode())
        .isEqualTo(403);
    assertThat(
            staffTwo
                .client()
                .getBytes("/api/v1/my-payslips/" + run.staffOnePayslipId() + "/pdf")
                .statusCode())
        .isEqualTo(403);
    assertThat(managerClient.get(world.runsUrl()).statusCode()).isEqualTo(403);
    assertThat(unitScopedClient.get(world.runsUrl()).statusCode()).isEqualTo(403);
    assertThat(otherHr.get(world.runsUrl() + "/" + run.runId()).statusCode()).isIn(403, 404);
    assertThat(otherHr.get("/api/v1/my-payslips/" + run.staffOnePayslipId()).statusCode())
        .isIn(403, 404);
  }

  private ClosedRun createAndCloseRun(String month) {
    world.closeTimesheet(month, staffOne.empId());
    String runId = world.approveRun(month, approver.client());
    long ver = fx.read(world.hr.get(world.runsUrl() + "/" + runId)).get("version").asLong();
    assertThat(
            world
                .hr
                .post(world.runsUrl() + "/" + runId + "/close", "{\"version\":" + ver + "}")
                .statusCode())
        .isEqualTo(200);
    return new ClosedRun(runId, world.findSlip(runId, staffOne.empId()).get("id").asString());
  }

  private record ClosedRun(String runId, String staffOnePayslipId) {}
}
