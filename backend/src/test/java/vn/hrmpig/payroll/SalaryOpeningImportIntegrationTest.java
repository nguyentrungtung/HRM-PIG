package vn.hrmpig.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.TestWorkbooks;

/**
 * Integration tests for opening employee salary Excel import (TASK-075, US-53, BR-44, AC4, AC6):
 * idempotent upsert by (company_id, employee_id, effective_from), all-or-nothing rollback on row
 * errors, strict dates, file validation, SENSITIVE:VIEW & scope checks, and audit logging.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class SalaryOpeningImportIntegrationTest extends IntegrationTestSupport {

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

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String unitOneId;
  private String unitTwoId;
  private ApiClient hr;
  private ApiClient payrollNoSensitive;
  private ApiClient unitScopedSensitive;

  @BeforeEach
  void setUp() {
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    owner = HrFixture.owner();
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);

    companyId = fx.newCompany("I" + HrFixture.suffix().substring(0, 5));
    unitOneId = fx.newUnit(companyId, "U1" + HrFixture.suffix().substring(0, 4), "Phòng A");
    unitTwoId = fx.newUnit(companyId, "U2" + HrFixture.suffix().substring(0, 4), "Phòng B");
    hr = fx.userWithRole(companyId, "HR");
    payrollNoSensitive = userWithPayrollRole("COMPANY", null, false);
    unitScopedSensitive = userWithPayrollRole("UNIT", unitOneId, true);
  }

  @AfterEach
  void tearDown() {
    if (fx != null) {
      fx.close();
    }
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

    EmpRef e1 = newEmp(unitOneId);
    EmpRef e2 = newEmp(unitOneId);
    EmpRef e3 = newEmp(unitTwoId);

    byte[] firstFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(
                    e1.code(),
                    "01/01/2026",
                    "10000000",
                    "10000000",
                    "500000",
                    "730000",
                    "1",
                    "0011223344",
                    "VCB",
                    "HN",
                    "Ăn trưa",
                    "Đầu kỳ"),
                List.of(
                    e2.code(),
                    "01/01/2026",
                    "12000000",
                    "12000000",
                    "0",
                    "0",
                    "0",
                    "",
                    "",
                    "",
                    "",
                    ""),
                List.of(
                    e3.code(),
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
                    "")));

    HttpResponse<String> firstRes = upload(hr, companyId, firstFile);
    assertThat(firstRes.statusCode()).as(firstRes.body()).isEqualTo(200);
    assertThat(fx.read(firstRes).get("imported").asInt()).isEqualTo(3);
    assertThat(
            count("select count(*) from pay_employee_salary where company_id = ?::uuid", companyId))
        .isEqualTo(3);

    byte[] secondFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(
                    e1.code(),
                    "01/01/2026",
                    "11500000",
                    "10500000",
                    "600000",
                    "730000",
                    "1",
                    "0011223344",
                    "VCB",
                    "HN",
                    "Ăn trưa",
                    "Cập nhật đầu kỳ"),
                List.of(
                    e2.code(),
                    "01/01/2026",
                    "12000000",
                    "12000000",
                    "0",
                    "0",
                    "0",
                    "",
                    "",
                    "",
                    "",
                    ""),
                List.of(
                    e3.code(),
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
                    "")));

    HttpResponse<String> secondRes = upload(hr, companyId, secondFile);
    assertThat(secondRes.statusCode()).as(secondRes.body()).isEqualTo(200);
    assertThat(fx.read(secondRes).get("imported").asInt()).isEqualTo(3);
    assertThat(
            count("select count(*) from pay_employee_salary where company_id = ?::uuid", companyId))
        .isEqualTo(3);

    HttpResponse<String> e1Salaries =
        hr.get(
            "/api/v1/companies/"
                + companyId
                + "/employees/"
                + e1.id()
                + "/salaries?asOf=2026-01-31");
    assertThat(e1Salaries.statusCode()).isEqualTo(200);
    JsonNode eff = fx.read(e1Salaries).get("effective");
    assertThat(eff.get("baseSalary").asLong()).isEqualTo(11_500_000L);
    assertThat(eff.get("insuranceSalary").asLong()).isEqualTo(10_500_000L);
    assertThat(eff.get("taxableAllowance").asLong()).isEqualTo(600_000L);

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
    EmpRef e1 = newEmp(unitOneId);
    EmpRef e2 = newEmp(unitOneId);
    EmpRef empOut = newEmp(unitTwoId);

    byte[] badRows =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1.code(), "01/01/2026", "10000000", "10000000"),
                List.of(e2.code(), "01/01/2026", "12000000", "12000000"),
                List.of("KHONG-TON-TAI", "01/01/2026", "10000000", "10000000"),
                List.of(e1.code(), "31/02/2026", "11000000", "11000000"),
                List.of(e2.code(), "01/02/2026", "-500", "10000000")));
    HttpResponse<String> res = upload(hr, companyId, badRows);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(422);
    JsonNode problem = fx.read(res);
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("totalRows").asInt()).isEqualTo(5);
    assertThat(problem.get("errors")).hasSize(3);
    assertThat(
            count("select count(*) from pay_employee_salary where company_id = ?::uuid", companyId))
        .isZero();

    byte[] dupInFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1.code(), "01/01/2026", "10000000", "10000000"),
                List.of(e1.code(), "01/01/2026", "11000000", "11000000")));
    HttpResponse<String> dupRes = upload(hr, companyId, dupInFile);
    assertThat(dupRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(dupRes).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(
            count("select count(*) from pay_employee_salary where company_id = ?::uuid", companyId))
        .isZero();

    byte[] outOfScopeFile =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(e1.code(), "01/01/2026", "10000000", "10000000"),
                List.of(empOut.code(), "01/01/2026", "10000000", "10000000")));
    assertThat(upload(unitScopedSensitive, companyId, outOfScopeFile).statusCode()).isEqualTo(422);
    assertThat(
            count("select count(*) from pay_employee_salary where company_id = ?::uuid", companyId))
        .isZero();

    byte[] missingHeader =
        TestWorkbooks.of(
            List.of("Mã nhân viên", "Ngày hiệu lực"), List.of(List.of(e1.code(), "01/01/2026")));
    HttpResponse<String> headerRes = upload(hr, companyId, missingHeader);
    assertThat(headerRes.statusCode()).isEqualTo(422);
    assertThat(fx.read(headerRes).get("code").asString()).isEqualTo("COMMON_IMPORT_FILE_INVALID");

    byte[] validOne =
        TestWorkbooks.of(HEADER, List.of(List.of(e1.code(), "01/01/2026", "10000000", "10000000")));
    assertThat(upload(payrollNoSensitive, companyId, validOne).statusCode()).isEqualTo(403);
  }

  private HttpResponse<String> upload(ApiClient client, String cid, byte[] bytes) {
    return client.postMultipart(
        "/api/v1/companies/" + cid + "/employee-salaries/opening-imports",
        "file",
        "luong.xlsx",
        TestWorkbooks.XLSX,
        bytes);
  }

  private EmpRef newEmp(String uid) {
    String id = fx.newEmployee(companyId, uid);
    HttpResponse<String> res = fx.admin().get("/api/v1/employees/" + id);
    return new EmpRef(id, fx.read(res).get("code").asString());
  }

  private ApiClient userWithPayrollRole(String scope, String unitId, boolean viewSensitive) {
    List<Map<String, String>> perms =
        List.of("VIEW", "CREATE", "UPDATE").stream()
            .map(a -> Map.of("feature", "PAYROLL", "action", a))
            .toList();
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                fx.write(
                    Map.of(
                        "name",
                        "SalaryRole " + HrFixture.suffix(),
                        "scope",
                        scope,
                        "viewSensitive",
                        viewSensitive,
                        "permissions",
                        perms)));
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = fx.accountWithEmail("sal-imp-" + HrFixture.suffix().toLowerCase() + "@test.vn");
    String accId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, email);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("roleId", roleId);
    if (unitId != null) {
      body.put("unitId", unitId);
    }
    HttpResponse<String> assign =
        fx.admin()
            .put("/api/v1/accounts/" + accId + "/companies/" + companyId + "/role", fx.write(body));
    assertThat(assign.statusCode()).as(assign.body()).isIn(200, 201, 204);
    return fx.login(email);
  }

  private long count(String sql, Object... args) {
    Long value = owner.queryForObject(sql, Long.class, args);
    return value == null ? 0 : value;
  }

  private record EmpRef(String id, String code) {}
}
