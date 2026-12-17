package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.TestWorkbooks;

/**
 * Integration tests for opening employee salary Excel import (TASK-075, US-53, BR-44, AC4, AC6).
 */
class SalaryOpeningImportIntegrationTest extends AbstractApiIntegrationTest {

  private static final List<String> HEADER =
      List.of(
          "Mã nhân viên",
          "Ngày hiệu lực",
          "Lương cơ bản",
          "Lương đóng bảo hiểm",
          "Phụ cấp chịu thuế",
          "Phụ cấp không chịu thuế",
          "Số người phụ thuộc",
          "Số tài khoản",
          "Ngân hàng",
          "Chi nhánh",
          "Chi tiết phụ cấp",
          "Ghi chú");
  private static final List<Map<String, String>> IMPORT_PERMS =
      List.of(
          Map.of("feature", "PAYROLL", "action", "VIEW"),
          Map.of("feature", "PAYROLL", "action", "CREATE"),
          Map.of("feature", "PAYROLL", "action", "UPDATE"));

  private String companyId;
  private String unitOneId;
  private String unitTwoId;
  private ApiClient hr;
  private ApiClient payrollNoSensitive;
  private ApiClient unitScopedSensitive;

  @BeforeEach
  void setUp() {
    companyId = fx.newCompany("I" + HrFixture.suffix().substring(0, 5));
    unitOneId = fx.newUnit(companyId, "U1" + HrFixture.suffix().substring(0, 4), "Phòng A");
    unitTwoId = fx.newUnit(companyId, "U2" + HrFixture.suffix().substring(0, 4), "Phòng B");
    hr = fx.userWithRole(companyId, "HR");
    payrollNoSensitive = fx.userWithCustomRole(companyId, "COMPANY", null, false, IMPORT_PERMS);
    unitScopedSensitive = fx.userWithCustomRole(companyId, "UNIT", unitOneId, true, IMPORT_PERMS);
  }

  @Test
  void downloadsTemplateAndUpsertsSalariesIdempotentlyWithAuditLog() throws Exception {
    HttpResponse<byte[]> tpl = hr.getBytes("/api/v1/salary-opening-import-template");
    assertThat(tpl.statusCode()).isEqualTo(200);
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(tpl.body()))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(2);
      assertThat(wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue())
          .isEqualTo("Mã nhân viên");
    }

    String e1Id = fx.newEmployee(companyId, unitOneId);
    String e1Code = fx.employeeCode(e1Id);
    String e2Code = fx.employeeCode(fx.newEmployee(companyId, unitOneId));
    String e3Code = fx.employeeCode(fx.newEmployee(companyId, unitTwoId));

    byte[] firstFile =
        TestWorkbooks.of(
            HEADER, sampleRows(e1Code, e2Code, e3Code, "10000000", "10000000", "500000", "Đầu kỳ"));
    HttpResponse<String> firstRes = upload(hr, firstFile);
    assertThat(firstRes.statusCode()).as(firstRes.body()).isEqualTo(200);
    assertThat(fx.read(firstRes).get("imported").asInt()).isEqualTo(3);
    assertThat(salaryCount()).isEqualTo(3);

    byte[] secondFile =
        TestWorkbooks.of(
            HEADER,
            sampleRows(e1Code, e2Code, e3Code, "11500000", "10500000", "600000", "Cập nhật"));
    HttpResponse<String> secondRes = upload(hr, secondFile);
    assertThat(secondRes.statusCode()).as(secondRes.body()).isEqualTo(200);
    assertThat(fx.read(secondRes).get("imported").asInt()).isEqualTo(3);
    assertThat(salaryCount()).isEqualTo(3);

    HttpResponse<String> e1Salaries =
        hr.get(
            "/api/v1/companies/" + companyId + "/employees/" + e1Id + "/salaries?asOf=2026-01-31");
    assertThat(e1Salaries.statusCode()).isEqualTo(200);
    JsonNode eff = fx.read(e1Salaries).get("effective");
    assertThat(eff.get("baseSalary").asLong()).isEqualTo(11_500_000L);
    assertThat(eff.get("insuranceSalary").asLong()).isEqualTo(10_500_000L);
    assertThat(eff.get("taxableAllowance").asLong()).isEqualTo(600_000L);
    assertThat(eff.get("nonTaxableAllowance").asLong()).isEqualTo(730_000L);

    List<Map<String, Object>> logs =
        owner.queryForList(
            "select action, fields::text as fields from audit_log"
                + " where company_id = ?::uuid and entity_type = 'EMPLOYEE_SALARY'",
            companyId);
    assertThat(logs.stream().map(r -> String.valueOf(r.get("action"))).toList())
        .contains("CREATE", "UPDATE");
    String allFields =
        logs.stream().map(r -> String.valueOf(r.get("fields"))).reduce("", String::concat);
    assertThat(allFields).doesNotContain("11500000").doesNotContain("0011223344");
  }

  @Test
  void rollsBackAllRowsOnAnyRowErrorAndValidatesFileAndPermissions() {
    String e1Code = fx.employeeCode(fx.newEmployee(companyId, unitOneId));
    String e2Code = fx.employeeCode(fx.newEmployee(companyId, unitOneId));
    String outCode = fx.employeeCode(fx.newEmployee(companyId, unitTwoId));

    byte[] badRows =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1Code, "01/01/2026", "10000000", "10000000"),
                List.of(e2Code, "01/01/2026", "12000000", "12000000"),
                List.of("KHONG-TON-TAI", "01/01/2026", "10000000", "10000000"),
                List.of(e1Code, "31/02/2026", "11000000", "11000000"),
                List.of(e2Code, "01/02/2026", "-500", "10000000")));
    HttpResponse<String> res = upload(hr, badRows);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(422);
    JsonNode problem = fx.read(res);
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("totalRows").asInt()).isEqualTo(5);
    assertThat(problem.get("errors")).hasSize(3);
    assertThat(salaryCount()).isZero();

    byte[] dupInFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1Code, "01/01/2026", "10000000", "10000000"),
                List.of(e1Code, "01/01/2026", "11000000", "11000000")));
    HttpResponse<String> dupRes = upload(hr, dupInFile);
    assertThat(dupRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(dupRes).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(salaryCount()).isZero();

    byte[] outOfScopeFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1Code, "01/01/2026", "10000000", "10000000"),
                List.of(outCode, "01/01/2026", "10000000", "10000000")));
    assertThat(upload(unitScopedSensitive, outOfScopeFile).statusCode()).isEqualTo(422);
    assertThat(salaryCount()).isZero();

    byte[] missingHeader =
        TestWorkbooks.of(
            List.of("Mã nhân viên", "Ngày hiệu lực"), List.of(List.of(e1Code, "01/01/2026")));
    HttpResponse<String> headerRes = upload(hr, missingHeader);
    assertThat(headerRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(headerRes).get("code").asString()).isEqualTo("COMMON_IMPORT_FILE_INVALID");

    byte[] validOne =
        TestWorkbooks.of(HEADER, List.of(List.of(e1Code, "01/01/2026", "10000000", "10000000")));
    assertThat(upload(payrollNoSensitive, validOne).statusCode()).isEqualTo(403);
    // Auth runs BEFORE untrusted file decompression/parsing (403, never 422).
    assertThat(upload(payrollNoSensitive, "not-an-xlsx".getBytes()).statusCode()).isEqualTo(403);
  }

  private static List<List<String>> sampleRows(
      String e1,
      String e2,
      String e3,
      String baseOne,
      String insOne,
      String taxOne,
      String noteOne) {
    return List.of(
        List.of(
            e1,
            "01/01/2026",
            baseOne,
            insOne,
            taxOne,
            "730.000",
            "1",
            "0011223344",
            "VCB",
            "HN",
            "Ăn trưa",
            noteOne),
        List.of(e2, "01/01/2026", "12000000", "12000000", "0", "0", "0", "", "", "", "", ""),
        List.of(
            e3,
            "01/01/2026",
            "15000000",
            "14000000",
            "1000000",
            "730000",
            "2",
            "8899001122",
            "TCB",
            "HCM",
            "",
            ""));
  }

  private HttpResponse<String> upload(ApiClient client, byte[] bytes) {
    return client.postMultipart(
        "/api/v1/companies/" + companyId + "/employee-salaries/opening-imports",
        "file",
        "luong.xlsx",
        TestWorkbooks.XLSX,
        bytes);
  }

  private long salaryCount() {
    return queryCount(
        "select count(*) from pay_employee_salary where company_id = ?::uuid", companyId);
  }
}
