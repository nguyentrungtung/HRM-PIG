package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;
import org.springframework.mail.SimpleMailMessage;
import tools.jackson.databind.JsonNode;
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

  private String companyId;
  private String otherCompanyId;
  private String unitId;
  private ApiClient hr;
  private ApiClient otherHr;
  private ApiClient approver;
  private ApiClient staffOneClient;
  private ApiClient staffTwoClient;
  private ApiClient managerClient;
  private ApiClient unitScopedClient;
  private String staffOneId;
  private String staffOneEmail;
  private String approverEmpId;

  @BeforeEach
  void setUpSelfServiceWorld() {
    companyId = fx.newCompany("MP" + HrFixture.suffix().substring(0, 4));
    otherCompanyId = fx.newCompany("MQ" + HrFixture.suffix().substring(0, 4));
    unitId = fx.newUnit(companyId, "MU" + HrFixture.suffix().substring(0, 4), "Phòng Kỹ thuật");
    otherHr = fx.userWithRole(otherCompanyId, "HR");
    managerClient = fx.userWithRole(companyId, "Quản lý");
    unitScopedClient = fx.userWithCustomRole(companyId, "UNIT", unitId, true, PAYROLL_VIEW);

    hr = createPerson("Nguyễn HR", "HR", false).client();
    Person app = createPerson("Trần Giám Đốc", "Quản lý", true);
    approver = app.client();
    approverEmpId = app.empId();
    Person x = createPerson("Nguyễn Văn Đạt", "Nhân viên", false);
    staffOneClient = x.client();
    staffOneId = x.empId();
    staffOneEmail = x.email();
    staffTwoClient = createPerson("Lê Thị Bình", "Nhân viên", false).client();

    initPayrollConfig();
  }

  @Test
  void employeeViewsOwnClosedPayslipDetailAndDownloadsVietnamesePdf() throws Exception {
    ClosedRun run = createAndCloseRun("2027-03");

    HttpResponse<String> listRes = staffOneClient.get("/api/v1/my-payslips");
    assertThat(listRes.statusCode()).as(listRes.body()).isEqualTo(200);
    JsonNode list = fx.read(listRes);
    assertThat(list).hasSize(1);
    assertThat(list.get(0).get("month").asString()).isEqualTo("2027-03");
    String slipId = list.get(0).get("id").asString();
    assertThat(slipId).isEqualTo(run.staffOnePayslipId());

    HttpResponse<String> detailRes = staffOneClient.get("/api/v1/my-payslips/" + slipId);
    assertThat(detailRes.statusCode()).isEqualTo(200);
    JsonNode detail = fx.read(detailRes);
    assertThat(detail.get("employeeName").asString()).isEqualTo("Nguyễn Văn Đạt");
    assertThat(detail.get("netAmount").asLong()).isPositive();
    assertThat(detail.get("items")).isNotEmpty();

    HttpResponse<byte[]> pdfRes = staffOneClient.getBytes("/api/v1/my-payslips/" + slipId + "/pdf");
    assertThat(pdfRes.statusCode()).isEqualTo(200);
    assertThat(pdfRes.headers().firstValue("Content-Type").orElse("")).contains("application/pdf");
    assertThat(new String(pdfRes.body(), 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
    try (PdfReader reader = new PdfReader(pdfRes.body())) {
      String extracted = new PdfTextExtractor(reader).getTextFromPage(1);
      assertThat(extracted)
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
    String runId = createDraftRun("2027-04");
    String slipId = findPayslipId(runId, staffOneId);

    assertThat(fx.read(staffOneClient.get("/api/v1/my-payslips"))).isEmpty();
    assertThat(staffOneClient.get("/api/v1/my-payslips/" + slipId).statusCode()).isEqualTo(404);
    assertThat(staffOneClient.getBytes("/api/v1/my-payslips/" + slipId + "/pdf").statusCode())
        .isEqualTo(404);
  }

  @Test
  void sendsPayslipPublishedNotificationAndEmailWithoutAnySalaryAmounts() {
    ClosedRun run = createAndCloseRun("2027-03");
    JsonNode detail = fx.read(staffOneClient.get("/api/v1/my-payslips/" + run.staffOnePayslipId()));
    String netPlain = Long.toString(detail.get("netAmount").asLong());
    String grossPlain = Long.toString(detail.get("grossAmount").asLong());

    await()
        .atMost(Duration.ofSeconds(8))
        .untilAsserted(() -> {
          assertThat(
                  queryCount(
                      "select count(*) from ntf_notification where company_id = ?::uuid"
                          + " and kind = 'PAYSLIP_PUBLISHED'",
                      companyId))
              .isGreaterThanOrEqualTo(1);
          ArgumentCaptor<SimpleMailMessage> captor =
              ArgumentCaptor.forClass(SimpleMailMessage.class);
          verify(mail, atLeastOnce()).send(captor.capture());
          List<SimpleMailMessage> toX =
              captor.getAllValues().stream()
                  .filter(m -> m.getTo() != null && List.of(m.getTo()).contains(staffOneEmail))
                  .toList();
          assertThat(toX).isNotEmpty();
          SimpleMailMessage msg = toX.get(toX.size() - 1);
          String combined = msg.getSubject() + "\n" + msg.getText();
          assertThat(combined)
              .contains("03/2027")
              .doesNotContain(netPlain)
              .doesNotContain(grossPlain)
              .doesNotContain("22000000")
              .doesNotContain("22.000.000");
        });

    String notifBody =
        owner.queryForObject(
            "select coalesce(title,'') || ' ' || coalesce(body,'') || ' ' || coalesce(link,'')"
                + " from ntf_notification where company_id = ?::uuid and kind = 'PAYSLIP_PUBLISHED'"
                + " limit 1",
            String.class,
            companyId);
    assertThat(notifBody)
        .contains("/my-payslips?month=2027-03")
        .doesNotContain(netPlain)
        .doesNotContain("22000000");
  }

  @Test
  void blocksIdorMissingSensitivePermissionUnitScopeAndCrossCompany() {
    ClosedRun run = createAndCloseRun("2027-03");

    // IDOR: Employee Y cannot view or download Employee X's payslip -> 403
    assertThat(staffTwoClient.get("/api/v1/my-payslips/" + run.staffOnePayslipId()).statusCode())
        .isEqualTo(403);
    assertThat(
            staffTwoClient
                .getBytes("/api/v1/my-payslips/" + run.staffOnePayslipId() + "/pdf")
                .statusCode())
        .isEqualTo(403);

    // Manager lacking PAYROLL:VIEW / SENSITIVE:VIEW -> 403; unit-scoped user -> 403
    String runsPath = "/api/v1/companies/" + companyId + "/payroll-runs";
    assertThat(managerClient.get(runsPath).statusCode()).isEqualTo(403);
    assertThat(unitScopedClient.get(runsPath).statusCode()).isEqualTo(403);

    // Cross-company HR cannot access company A's run or payslip -> 403/404
    assertThat(otherHr.get(runsPath + "/" + run.runId()).statusCode()).isIn(403, 404);
    assertThat(otherHr.get("/api/v1/my-payslips/" + run.staffOnePayslipId()).statusCode())
        .isIn(403, 404);
  }

  // ------------------------------------------------------------------------------- helpers

  private Person createPerson(String fullName, String role, boolean unitScoped) {
    String email = "mp-" + HrFixture.suffix().toLowerCase() + "@test.vn";
    fx.accountWithEmail(email);
    final String accId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, email);
    String roleId = null;
    for (JsonNode r : fx.read(fx.admin().get("/api/v1/companies/" + companyId + "/roles"))) {
      if (role.equals(r.get("name").asString())) {
        roleId = r.get("id").asString();
      }
    }
    Map<String, Object> assign = new LinkedHashMap<>();
    assign.put("roleId", roleId);
    if (unitScoped) {
      assign.put("unitId", unitId);
    }
    fx.admin()
        .put("/api/v1/accounts/" + accId + "/companies/" + companyId + "/role", fx.write(assign));
    Map<String, Object> prof = HrFixture.profile(companyId, unitId, HrFixture.nationalId(), email);
    prof.put("fullName", fullName);
    String empId =
        fx.read(fx.admin().post("/api/v1/employees", fx.write(prof))).get("id").asString();
    return new Person(empId, email, fx.login(email));
  }

  private void initPayrollConfig() {
    hr.put("/api/v1/companies/" + companyId + "/work-schedule", "{\"weeklyDaysOff\":[6,7]}");
    String shiftId =
        fx.read(
                hr.post(
                    "/api/v1/companies/" + companyId + "/shifts",
                    "{\"name\":\"HC\",\"startTime\":\"08:30\",\"endTime\":\"17:30\","
                        + "\"breakMinutes\":90,\"lateGraceMinutes\":0,"
                        + "\"earlyLeaveGraceMinutes\":0}"))
            .get("id")
            .asString();
    hr.post(
        "/api/v1/companies/" + companyId + "/shift-assignments",
        fx.write(
            Map.of(
                "shiftId",
                shiftId,
                "targetType",
                "UNIT",
                "unitId",
                unitId,
                "fromDate",
                "2026-01-01")));
    String formulaJson =
        """
        {"note":"v1","items":[
          {"code":"luong_theo_cong","name":"Lương theo công","kind":"TAXABLE_INCOME","displayOrder":1,
           "expression":"if(cong_chuan > 0, luong_co_ban / cong_chuan * cong_huong_luong, 0)"},
          {"code":"tong_thu_nhap","name":"Tổng thu nhập","kind":"TAXABLE_INCOME","displayOrder":2,
           "expression":"luong_theo_cong + thuong"},
          {"code":"bhxh_nld","name":"BHXH","kind":"DEDUCTION","displayOrder":3,
           "expression":"min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld"},
          {"code":"thu_nhap_tinh_thue","name":"Thu nhập tính thuế","kind":"TAXABLE_INCOME","displayOrder":4,
           "expression":"max(0, tong_thu_nhap - bhxh_nld - giam_tru_ban_than)"},
          {"code":"thue_tncn","name":"Thuế TNCN","kind":"DEDUCTION","displayOrder":5,
           "expression":"pit(thu_nhap_tinh_thue)"},
          {"code":"thuc_linh","name":"Thực lĩnh","kind":"TAXABLE_INCOME","displayOrder":6,
           "expression":"tong_thu_nhap - bhxh_nld - thue_tncn - khau_tru_khac"}]}\
        """;
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/payroll-formula-sets", formulaJson)
                .statusCode())
        .isEqualTo(201);
    String taxUrl = "/api/v1/companies/" + companyId + "/payroll-tax-tables";
    hr.post(
        taxUrl,
        """
        {"tableType":"INSURANCE","effectiveFrom":"2026-01-01","insurance":{"items":[
          {"code":"BHXH","employeeRatePct":8,"capAmount":46800000},
          {"code":"BHYT","employeeRatePct":1.5,"capAmount":46800000},
          {"code":"BHTN","employeeRatePct":1,"capAmount":99200000}]}}\
        """);
    hr.post(
        taxUrl,
        """
        {"tableType":"FAMILY_DEDUCTION","effectiveFrom":"2026-01-01",
         "familyDeduction":{"selfDeduction":11000000,"dependentDeduction":4400000}}\
        """);
    hr.post(
        taxUrl,
        """
        {"tableType":"PIT_BRACKET","effectiveFrom":"2026-01-01","pit":{"brackets":[
          {"level":1,"fromAmount":0,"toAmount":5000000,"ratePct":5},
          {"level":2,"fromAmount":5000000,"ratePct":10}]}}\
        """);
    hr.post(
        "/api/v1/companies/" + companyId + "/employees/" + staffOneId + "/salaries",
        """
        {"effectiveFrom":"2026-01-01","baseSalary":22000000,"insuranceSalary":20000000,
         "taxableAllowance":0,"nonTaxableAllowance":0,"dependentsCount":0,
         "bankAccount":"0011002233445","bankName":"Vietcombank","bankBranch":"SGD"}\
        """);

    for (JsonNode t : fx.read(hr.get("/api/v1/companies/" + companyId + "/request-types"))) {
      if ("PAYROLL_RUN".equals(t.get("templateCode").asString())) {
        Map<String, Object> put = new LinkedHashMap<>();
        put.put("name", t.get("name").asString());
        put.put("description", "Duyệt lương");
        put.put("fields", json.convertValue(t.get("fields"), List.class));
        put.put(
            "steps",
            List.of(Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", approverEmpId)));
        put.put("version", t.get("version").asLong());
        assertThat(
                hr.put("/api/v1/request-types/" + t.get("id").asString(), fx.write(put))
                    .statusCode())
            .isEqualTo(200);
      }
    }
  }

  private String createDraftRun(String month) {
    String ts = "/api/v1/companies/" + companyId + "/timesheets/" + month;
    hr.post(ts + "/recompute", "{}");
    java.time.YearMonth ym = java.time.YearMonth.parse(month);
    for (int d = 1; d <= ym.lengthOfMonth(); d++) {
      java.time.LocalDate day = ym.atDay(d);
      if (day.getDayOfWeek().getValue() <= 5) {
        hr.put(
            ts + "/days/" + staffOneId + "/" + day, "{\"codes\":[\"WORK\"],\"reason\":\"Test\"}");
      }
    }
    assertThat(hr.post(ts + "/close", "{}").statusCode()).isEqualTo(200);
    String runId =
        fx.read(
                hr.post(
                    "/api/v1/companies/" + companyId + "/payroll-runs",
                    fx.write(Map.of("month", month))))
            .get("id")
            .asString();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(hr.get("/api/v1/companies/" + companyId + "/payroll-runs/" + runId))
                        .get("calcStatus")
                        .asString())
                .isEqualTo("READY"));
    return runId;
  }

  private ClosedRun createAndCloseRun(String month) {
    String runId = createDraftRun(month);
    String base = "/api/v1/companies/" + companyId + "/payroll-runs/" + runId;
    long v1 = fx.read(hr.get(base)).get("version").asLong();
    String reqId =
        fx.read(hr.post(base + "/submit", fx.write(Map.of("version", v1))))
            .get("workflowRequestId")
            .asString();
    assertThat(approver.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(
            () -> assertThat(fx.read(hr.get(base)).get("status").asString()).isEqualTo("APPROVED"));
    long v2 = fx.read(hr.get(base)).get("version").asLong();
    assertThat(hr.post(base + "/close", fx.write(Map.of("version", v2))).statusCode())
        .isEqualTo(200);
    return new ClosedRun(runId, findPayslipId(runId, staffOneId));
  }

  private String findPayslipId(String runId, String employeeId) {
    for (JsonNode item :
        fx.read(hr.get("/api/v1/companies/" + companyId + "/payroll-runs/" + runId + "/payslips"))
            .get("content")) {
      if (employeeId.equals(item.get("employeeId").asString())) {
        return item.get("id").asString();
      }
    }
    throw new AssertionError("No payslip for " + employeeId);
  }

  private record Person(String empId, String email, ApiClient client) {}

  private record ClosedRun(String runId, String staffOnePayslipId) {}
}
