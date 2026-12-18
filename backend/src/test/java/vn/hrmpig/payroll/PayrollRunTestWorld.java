package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;

/** Shared test world for {@link PayrollRunIntegrationTest} and {@link MyPayslipIntegrationTest}. */
final class PayrollRunTestWorld {

  final HrFixture fx;
  final JdbcTemplate owner;
  final JsonMapper json;
  final String companyId;
  final String unitId;
  final ApiClient hr;

  PayrollRunTestWorld(HrFixture fx, JdbcTemplate owner, JsonMapper json, String prefix) {
    this(fx, owner, json, prefix, false);
  }

  PayrollRunTestWorld(
      HrFixture fx, JdbcTemplate owner, JsonMapper json, String prefix, boolean fullVietnamPit) {
    this.fx = fx;
    this.owner = owner;
    this.json = json;
    this.companyId = fx.newCompany(prefix + HrFixture.suffix().substring(0, 4));
    this.unitId = fx.newUnit(companyId, "U" + HrFixture.suffix().substring(0, 5), "Phòng KT");
    this.hr = createPerson("Nguyễn HR", "HR", false).client();
    seedScheduleAndFormula(fullVietnamPit);
  }

  String runsUrl() {
    return "/api/v1/companies/" + companyId + "/payroll-runs";
  }

  Person createPerson(String fullName, String role, boolean unitScoped) {
    String email = "pr-" + HrFixture.suffix().toLowerCase() + "@test.vn";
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

  void seedSalary(
      String empId, long base, long ins, long taxAllow, long nonTax, int deps, String stk) {
    String body =
        ("{\"effectiveFrom\":\"2026-01-01\",\"baseSalary\":%d,\"insuranceSalary\":%d,"
                + "\"taxableAllowance\":%d,\"nonTaxableAllowance\":%d,\"dependentsCount\":%d,"
                + "\"bankAccount\":\"%s\",\"bankName\":\"Vietcombank\",\"bankBranch\":\"SGD\"}")
            .formatted(base, ins, taxAllow, nonTax, deps, stk);
    assertThat(
            hr.post("/api/v1/companies/" + companyId + "/employees/" + empId + "/salaries", body)
                .statusCode())
        .isEqualTo(201);
  }

  void configureApprovalRoute(String... approverEmployeeIds) {
    for (JsonNode t : fx.read(hr.get("/api/v1/companies/" + companyId + "/request-types"))) {
      if ("PAYROLL_RUN".equals(t.get("templateCode").asString())) {
        Map<String, Object> put = new LinkedHashMap<>();
        put.put("name", t.get("name").asString());
        put.put("description", "Duyệt kỳ lương");
        put.put("fields", json.convertValue(t.get("fields"), List.class));
        put.put(
            "steps",
            List.of(approverEmployeeIds).stream()
                .map(id -> Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", id))
                .toList());
        put.put("version", t.get("version").asLong());
        assertThat(
                hr.put("/api/v1/request-types/" + t.get("id").asString(), fx.write(put))
                    .statusCode())
            .isEqualTo(200);
      }
    }
  }

  void closeTimesheet(String month, String... workedEmployeeIds) {
    String ts = "/api/v1/companies/" + companyId + "/timesheets/" + month;
    assertThat(hr.post(ts + "/recompute", "{}").statusCode()).isEqualTo(200);
    YearMonth ym = YearMonth.parse(month);
    for (int d = 1; d <= ym.lengthOfMonth(); d++) {
      LocalDate day = ym.atDay(d);
      if (day.getDayOfWeek().getValue() <= 5) {
        for (String empId : workedEmployeeIds) {
          hr.put(ts + "/days/" + empId + "/" + day, "{\"codes\":[\"WORK\"],\"reason\":\"Test\"}");
        }
      }
    }
    assertThat(hr.post(ts + "/close", "{}").statusCode()).isEqualTo(200);
  }

  JsonNode createAndAwaitReady(String month) {
    HttpResponse<String> res = hr.post(runsUrl(), "{\"month\":\"" + month + "\"}");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(202);
    return awaitReady(fx.read(res).get("id").asString(), 1);
  }

  JsonNode awaitReady(String runId, int minGen) {
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode d = fx.read(hr.get(runsUrl() + "/" + runId));
          assertThat(d.get("calcGeneration").asInt()).isGreaterThanOrEqualTo(minGen);
          assertThat(d.get("calcStatus").asString()).isEqualTo("READY");
        });
    return fx.read(hr.get(runsUrl() + "/" + runId));
  }

  JsonNode submit(String runId, long version) {
    HttpResponse<String> res =
        hr.post(runsUrl() + "/" + runId + "/submit", "{\"version\":" + version + "}");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return fx.read(res);
  }

  String approveRun(String month, ApiClient... approvers) {
    JsonNode run = createAndAwaitReady(month);
    String runId = run.get("id").asString();
    String reqId = submit(runId, run.get("version").asLong()).get("workflowRequestId").asString();
    for (ApiClient app : approvers) {
      assertThat(app.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
          .isEqualTo(200);
    }
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(fx.read(hr.get(runsUrl() + "/" + runId)).get("status").asString())
                .isEqualTo("APPROVED"));
    return runId;
  }

  JsonNode findSlip(String runId, String employeeId) {
    for (JsonNode item : fx.read(hr.get(runsUrl() + "/" + runId + "/payslips")).get("content")) {
      if (employeeId.equals(item.get("employeeId").asString())) {
        return item;
      }
    }
    throw new AssertionError("No payslip for " + employeeId);
  }

  private void seedScheduleAndFormula(boolean fullVietnamPit) {
    hr.put("/api/v1/companies/" + companyId + "/work-schedule", "{\"weeklyDaysOff\":[6,7]}");
    String shiftBody =
        "{\"name\":\"HC\",\"startTime\":\"08:30\",\"endTime\":\"17:30\","
            + "\"breakMinutes\":90,\"lateGraceMinutes\":0,\"earlyLeaveGraceMinutes\":0}";
    String shiftId =
        fx.read(hr.post("/api/v1/companies/" + companyId + "/shifts", shiftBody))
            .get("id")
            .asString();
    hr.post(
        "/api/v1/companies/" + companyId + "/shift-assignments",
        ("{\"shiftId\":\"%s\",\"targetType\":\"UNIT\",\"unitId\":\"%s\","
                + "\"fromDate\":\"2026-01-01\"}")
            .formatted(shiftId, unitId));
    String formulaJson =
        """
        {"note":"v1","items":[
          {"code":"luong_theo_cong","name":"Lương theo công","kind":"TAXABLE_INCOME",
           "displayOrder":1,
           "expression":"if(cong_chuan > 0, luong_co_ban / cong_chuan * cong_huong_luong, 0)"},
          {"code":"luong_lam_them","name":"Lương làm thêm giờ","kind":"TAXABLE_INCOME",
           "displayOrder":2,
           "expression":"if(cong_chuan > 0, luong_co_ban / cong_chuan / 8 * (gio_lam_them_ngay_thuong * he_so_ot_ngay_thuong + gio_lam_them_ngay_nghi * he_so_ot_ngay_nghi + gio_lam_them_ngay_le * he_so_ot_ngay_le), 0)"},
          {"code":"tong_thu_nhap","name":"Tổng thu nhập","kind":"TAXABLE_INCOME",
           "displayOrder":3,
           "expression":"luong_theo_cong + luong_lam_them + phu_cap + phu_cap_khong_chiu_thue + thuong"},
          {"code":"bhxh_nld","name":"BHXH","kind":"DEDUCTION","displayOrder":4,
           "expression":"min(luong_dong_bh, tran_bhxh_bhyt) * ty_le_bhxh_nld"},
          {"code":"bhyt_nld","name":"BHYT","kind":"DEDUCTION","displayOrder":5,
           "expression":"min(luong_dong_bh, tran_bhyt) * ty_le_bhyt_nld"},
          {"code":"bhtn_nld","name":"BHTN","kind":"DEDUCTION","displayOrder":6,
           "expression":"min(luong_dong_bh, tran_bhtn) * ty_le_bhtn_nld"},
          {"code":"giam_tru_gia_canh","name":"Giảm trừ","kind":"NON_TAXABLE_INCOME",
           "displayOrder":7,
           "expression":"giam_tru_ban_than + so_nguoi_phu_thuoc * giam_tru_phu_thuoc"},
          {"code":"thu_nhap_tinh_thue","name":"Thu nhập tính thuế","kind":"TAXABLE_INCOME",
           "displayOrder":8,
           "expression":"max(0, tong_thu_nhap - phu_cap_khong_chiu_thue - bhxh_nld - bhyt_nld - bhtn_nld - giam_tru_gia_canh)"},
          {"code":"thue_tncn","name":"Thuế TNCN","kind":"DEDUCTION","displayOrder":9,
           "expression":"pit(thu_nhap_tinh_thue)"},
          {"code":"thuc_linh","name":"Thực lĩnh","kind":"TAXABLE_INCOME","displayOrder":10,
           "expression":"tong_thu_nhap - bhxh_nld - bhyt_nld - bhtn_nld - thue_tncn - khau_tru_khac"}]}\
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
    hr.post(taxUrl, pitBracketsJson(fullVietnamPit));
  }

  private static String pitBracketsJson(boolean fullVietnamPit) {
    if (fullVietnamPit) {
      String sevenBrackets =
          """
          {"tableType":"PIT_BRACKET","effectiveFrom":"2026-01-01","pit":{"brackets":[
            {"level":1,"fromAmount":0,"toAmount":5000000,"ratePct":5},
            {"level":2,"fromAmount":5000000,"toAmount":10000000,"ratePct":10},
            {"level":3,"fromAmount":10000000,"toAmount":18000000,"ratePct":15},
            {"level":4,"fromAmount":18000000,"toAmount":32000000,"ratePct":20},
            {"level":5,"fromAmount":32000000,"toAmount":52000000,"ratePct":25},
            {"level":6,"fromAmount":52000000,"toAmount":80000000,"ratePct":30},
            {"level":7,"fromAmount":80000000,"ratePct":35}]}}\
          """;
      return sevenBrackets;
    }
    String threeBrackets =
        """
        {"tableType":"PIT_BRACKET","effectiveFrom":"2026-01-01","pit":{"brackets":[
          {"level":1,"fromAmount":0,"toAmount":5000000,"ratePct":5},
          {"level":2,"fromAmount":5000000,"toAmount":10000000,"ratePct":10},
          {"level":3,"fromAmount":10000000,"ratePct":15}]}}\
        """;
    return threeBrackets;
  }

  record Person(String empId, String email, ApiClient client) {}
}
