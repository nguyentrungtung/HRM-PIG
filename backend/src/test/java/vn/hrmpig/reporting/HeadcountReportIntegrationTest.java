package vn.hrmpig.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.crypto.password.PasswordEncoder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * Integration tests for US-23 / UC-15 (consolidated headcount report, unit drill-down, 2-sheet
 * formula-safe Excel export, scope isolation).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class HeadcountReportIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(993_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  private HrFixture fx;
  private String companyA;
  private String companyB;
  private String unitA1;
  private String unitA2;
  private String unitB1;

  @BeforeEach
  void setupCompanies() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    long n = SEQ.incrementAndGet();
    companyA = fx.newCompany("RPT1" + (n % 10000));
    companyB = fx.newCompany("RPT2" + (n % 10000));
    unitA1 = fx.newUnit(companyA, "U1" + (n % 10000), "Phòng Kỹ thuật");
    unitA2 = fx.newUnit(companyA, "U2" + (n % 10000), "Phòng Kinh doanh");
    unitB1 = fx.newUnit(companyB, "UB" + (n % 10000), "Phòng Vận hành");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void groupScopedUserSeesAllCompaniesAndGroupTotal() {
    // Company A: 1 stayer hired 2027-02-10, 1 joiner on 2027-03-05
    createEmployeeWithHire(companyA, unitA1, "2027-02-10", null, "Nguyễn Văn A");
    createEmployeeWithHire(companyA, unitA2, "2027-03-05", null, "Trần Thị B");
    // Company B (mark INACTIVE afterwards): 1 stayer hired 2027-01-15, leaves 2027-03-20
    createEmployeeWithHire(companyB, unitB1, "2027-01-15", "2027-03-20", "Lê Văn C");
    HrFixture.owner()
        .update("update org_company set status = 'INACTIVE' where id = ?::uuid", companyB);

    String groupReporterEmail = createGroupReporter(companyA);
    ApiClient groupReporter = fx.login(groupReporterEmail);

    HttpResponse<String> res = groupReporter.get("/api/v1/reports/headcount?month=2027-03");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode body = fx.read(res);
    assertThat(body.get("scope").asString()).isEqualTo("GROUP");
    assertThat(body.get("month").asString()).isEqualTo("2027-03");

    Map<String, JsonNode> byCompany = new LinkedHashMap<>();
    body.get("companies").forEach(c -> byCompany.put(c.get("companyId").asString(), c));
    assertThat(byCompany).containsKeys(companyA, companyB);

    JsonNode rowA = byCompany.get(companyA);
    assertThat(rowA.get("opening").asLong()).isEqualTo(1);
    assertThat(rowA.get("joined").asLong()).isEqualTo(1);
    assertThat(rowA.get("left").asLong()).isZero();
    assertThat(rowA.get("closing").asLong()).isEqualTo(2);

    JsonNode rowB = byCompany.get(companyB);
    assertThat(rowB.get("companyStatus").asString()).isEqualTo("INACTIVE");
    assertThat(rowB.get("opening").asLong()).isEqualTo(1);
    assertThat(rowB.get("joined").asLong()).isZero();
    assertThat(rowB.get("left").asLong()).isEqualTo(1);
    assertThat(rowB.get("closing").asLong()).isZero();

    long sumOpening = 0;
    long sumJoined = 0;
    long sumLeft = 0;
    long sumClosing = 0;
    for (JsonNode c : body.get("companies")) {
      sumOpening += c.get("opening").asLong();
      sumJoined += c.get("joined").asLong();
      sumLeft += c.get("left").asLong();
      sumClosing += c.get("closing").asLong();
    }

    JsonNode total = body.get("groupTotal");
    assertThat(total.isNull()).isFalse();
    assertThat(total.get("opening").asLong()).isEqualTo(sumOpening).isGreaterThanOrEqualTo(2);
    assertThat(total.get("joined").asLong()).isEqualTo(sumJoined).isGreaterThanOrEqualTo(1);
    assertThat(total.get("left").asLong()).isEqualTo(sumLeft).isGreaterThanOrEqualTo(1);
    assertThat(total.get("closing").asLong())
        .isEqualTo(sumClosing)
        .isEqualTo(sumOpening + sumJoined - sumLeft);

    // Invalid month format -> 400
    assertThat(groupReporter.get("/api/v1/reports/headcount?month=2027-13").statusCode())
        .isEqualTo(400);
  }

  @Test
  void companyScopedUserSeesOnlyOwnCompanyWithoutGroupTotal() {
    createEmployeeWithHire(companyA, unitA1, "2027-02-01", null, "Nhân sự A1");
    createEmployeeWithHire(companyA, unitA2, "2027-02-01", null, "Nhân sự A2");
    createEmployeeWithHire(companyB, unitB1, "2027-02-01", null, "Nhân sự B1");

    ApiClient hrA = fx.userWithRole(companyA, "HR");
    HttpResponse<String> res = hrA.get("/api/v1/reports/headcount?month=2027-03");
    assertThat(res.statusCode()).isEqualTo(200);
    JsonNode body = fx.read(res);
    assertThat(body.get("scope").asString()).isEqualTo("COMPANY");
    assertThat(body.get("groupTotal").isNull()).isTrue();
    assertThat(body.get("companies").size()).isEqualTo(1);
    assertThat(body.get("companies").get(0).get("companyId").asString()).isEqualTo(companyA);
    assertThat(body.get("companies").get(0).get("closing").asLong()).isEqualTo(2);

    // Company A user cannot drill down into company B
    assertThat(
            hrA.get("/api/v1/reports/headcount/companies/" + companyB + "/units?month=2027-03")
                .statusCode())
        .isEqualTo(403);

    // UNIT-scoped Manager only sees unitA1's headcount, no groupTotal
    String managerEmail = createUnitManager(companyA, unitA1);
    ApiClient manager = fx.login(managerEmail);
    HttpResponse<String> mgrRes = manager.get("/api/v1/reports/headcount?month=2027-03");
    assertThat(mgrRes.statusCode()).isEqualTo(200);
    JsonNode mgrBody = fx.read(mgrRes);
    assertThat(mgrBody.get("scope").asString()).isEqualTo("UNIT");
    assertThat(mgrBody.get("groupTotal").isNull()).isTrue();
    assertThat(mgrBody.get("companies").get(0).get("closing").asLong()).isEqualTo(1);

    // Unauthenticated -> 401; Employee without REPORTS:VIEW -> 403
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/reports/headcount?month=2027-03").statusCode()).isEqualTo(401);
    }
    ApiClient empClient = fx.userWithRole(companyA, "Nhân viên");
    assertThat(empClient.get("/api/v1/reports/headcount?month=2027-03").statusCode())
        .isEqualTo(403);
  }

  @Test
  void drillsDownUnitsAndExportsFormulaSafeExcel() throws IOException {
    // Rename unitA1 to a formula-injection string to verify SEC-14 escaping in Excel export
    HrFixture.owner().update("update org_unit set name = '=SUM(1,1)' where id = ?::uuid", unitA1);

    String emp1 = createEmployeeWithHire(companyA, unitA1, "2027-01-10", null, "NV Prob");
    String emp2 = createEmployeeWithHire(companyA, unitA2, "2027-01-10", null, "NV Fixed");
    addContract(emp1, "PROBATION", "2027-03-01", "2027-04-20"); // expiring <= 30d from 2027-03-31
    addContract(emp2, "FIXED_TERM", "2027-01-10", "2028-01-09");

    ApiClient hrA = fx.userWithRole(companyA, "HR");
    HttpResponse<String> drill =
        hrA.get("/api/v1/reports/headcount/companies/" + companyA + "/units?month=2027-03");
    assertThat(drill.statusCode()).isEqualTo(200);
    Map<String, JsonNode> byUnit = new LinkedHashMap<>();
    fx.read(drill).forEach(u -> byUnit.put(u.get("unitId").asString(), u));
    assertThat(byUnit.get(unitA1).get("contracts").get("probation").asLong()).isEqualTo(1);
    assertThat(byUnit.get(unitA1).get("expiringContracts").asLong()).isEqualTo(1);
    assertThat(byUnit.get(unitA2).get("contracts").get("fixedTerm").asLong()).isEqualTo(1);

    HttpResponse<byte[]> exported =
        hrA.getBytes("/api/v1/reports/headcount/export?month=2027-03&companyId=" + companyA);
    assertThat(exported.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(exported.body()))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(2);
      Sheet unitSheet = wb.getSheet("Chi tiết theo đơn vị");
      assertThat(unitSheet).isNotNull();
      boolean foundEscaped = false;
      for (int r = 1; r <= unitSheet.getLastRowNum(); r++) {
        String cell = unitSheet.getRow(r).getCell(2).getStringCellValue();
        if ("'=SUM(1,1)".equals(cell)) {
          foundEscaped = true;
        }
      }
      assertThat(foundEscaped).isTrue();
    }

    Integer exportLogs =
        HrFixture.owner()
            .queryForObject(
                "select count(*) from audit_log where company_id = ?::uuid and action = 'EXPORT'"
                    + " and entity_type = 'HEADCOUNT_REPORT'",
                Integer.class,
                companyA);
    assertThat(exportLogs).isGreaterThanOrEqualTo(1);
  }

  @Test
  void countsNoContractTurnoverAndHistoricalUnitAssignmentInTwoSheetExcel() throws IOException {
    // 1. empTransferred started in unitA1, transferred to unitA2 on 2027-04-01 (effective April)
    String empTransferred =
        createEmployeeWithHire(companyA, unitA1, "2027-01-01", null, "NV Điều chuyển");
    addContract(empTransferred, "INDEFINITE", "2027-01-01", null);
    // Insert PRIMARY assignment history: unitA1 until 2027-03-31, unitA2 from 2027-04-01; and
    // update
    // emp_employee.unit_id to unitA2 (simulating April transfer already applied)
    UUID groupId = organization.groupId();
    HrFixture.owner()
        .update(
            "update emp_assignment set end_date = '2027-03-31' where employee_id = ?::uuid"
                + " and kind = 'PRIMARY'",
            empTransferred);
    HrFixture.owner()
        .update(
            "insert into emp_assignment (id, group_id, company_id, employee_id, kind, unit_id,"
                + " job_title, start_date, end_date, created_at, updated_at, version)"
                + " values (?::uuid, ?, ?::uuid, ?::uuid, 'PRIMARY', ?::uuid, 'Trưởng nhóm',"
                + " '2027-04-01', null, now(), now(), 0)",
            UUID.randomUUID().toString(),
            groupId,
            companyA,
            empTransferred,
            unitA2);
    HrFixture.owner()
        .update(
            "update emp_employee set unit_id = ?::uuid where id = ?::uuid", unitA2, empTransferred);

    // 2. Two employees in unitA1 without contracts at end of March 2027
    createEmployeeWithHire(companyA, unitA1, "2027-02-01", null, "NV Chưa HĐ 1");
    createEmployeeWithHire(companyA, unitA1, "2027-03-10", null, "NV Chưa HĐ 2");
    // 3. One employee in unitA1 who leaves on 2027-03-15 -> opening +1, left +1
    createEmployeeWithHire(companyA, unitA1, "2027-01-15", "2027-03-15", "NV Nghỉ T3");

    ApiClient hrA = fx.userWithRole(companyA, "HR");
    HttpResponse<String> summaryRes = hrA.get("/api/v1/reports/headcount?month=2027-03");
    assertThat(summaryRes.statusCode()).isEqualTo(200);
    JsonNode comp = fx.read(summaryRes).get("companies").get(0);
    // opening=3 (empTransferred, noContract1, leaver), joined=1 (noContract2), left=1, closing=3
    assertThat(comp.get("opening").asLong()).isEqualTo(3);
    assertThat(comp.get("joined").asLong()).isEqualTo(1);
    assertThat(comp.get("left").asLong()).isEqualTo(1);
    assertThat(comp.get("closing").asLong()).isEqualTo(3);
    assertThat(comp.get("contracts").get("indefinite").asLong()).isEqualTo(1);
    assertThat(comp.get("contracts").get("noContract").asLong()).isEqualTo(2);
    // turnover = 1 / ((3 + 3) / 2) * 100 = 33.33
    assertThat(comp.get("turnoverRatePct").asDouble()).isEqualTo(33.33);

    // Drill-down for 2027-03 places empTransferred in unitA1 (not unitA2!)
    HttpResponse<String> drillRes =
        hrA.get("/api/v1/reports/headcount/companies/" + companyA + "/units?month=2027-03");
    assertThat(drillRes.statusCode()).isEqualTo(200);
    Map<String, JsonNode> byUnit = new LinkedHashMap<>();
    fx.read(drillRes).forEach(u -> byUnit.put(u.get("unitId").asString(), u));
    assertThat(byUnit.get(unitA1).get("closing").asLong()).isEqualTo(3);
    assertThat(byUnit.get(unitA2).get("closing").asLong()).isZero();

    HttpResponse<byte[]> excelRes = hrA.getBytes("/api/v1/reports/headcount/export?month=2027-03");
    assertThat(excelRes.statusCode()).isEqualTo(200);
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(excelRes.body()))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(2);
      assertThat(wb.getSheetAt(0).getSheetName()).isEqualTo("Tổng hợp theo công ty");
      assertThat(wb.getSheetAt(1).getSheetName()).isEqualTo("Chi tiết theo đơn vị");
    }
  }

  private String createEmployeeWithHire(
      String companyId, String unitId, String hireDate, String leavingOn, String fullName) {
    Map<String, Object> body =
        HrFixture.profile(companyId, unitId, HrFixture.nationalId(), HrFixture.email());
    body.put("hireDate", hireDate);
    body.put("fullName", fullName);
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String empId = fx.read(created).get("id").asString();
    if (leavingOn != null) {
      HttpResponse<String> leave =
          fx.admin()
              .put(
                  "/api/v1/employees/" + empId + "/leaving",
                  "{\"lastDay\":\"" + leavingOn + "\",\"reason\":\"Nghỉ việc\"}");
      assertThat(leave.statusCode()).as(leave.body()).isEqualTo(204);
    }
    return empId;
  }

  private void addContract(String empId, String type, String startDate, String endDate) {
    String body =
        endDate == null
            ? "{\"number\":\"HD-%d\",\"type\":\"%s\",\"startDate\":\"%s\"}"
                .formatted(SEQ.incrementAndGet(), type, startDate)
            : "{\"number\":\"HD-%d\",\"type\":\"%s\",\"startDate\":\"%s\",\"endDate\":\"%s\"}"
                .formatted(SEQ.incrementAndGet(), type, startDate, endDate);
    HttpResponse<String> res = fx.admin().post("/api/v1/employees/" + empId + "/contracts", body);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
  }

  private String createGroupReporter(String homeCompany) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + homeCompany + "/roles",
                "{\"name\":\"GroupReport-"
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\"GROUP\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"REPORTS\",\"action\":\"VIEW\"}]}");
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = "group-report-" + SEQ.incrementAndGet() + "@example.com";
    fx.accountWithEmail(email);
    HrFixture.owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            homeCompany,
            roleId,
            email);
    return email;
  }

  private String createUnitManager(String companyId, String unitId) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                "{\"name\":\"UnitMgr-"
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\"UNIT\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"REPORTS\",\"action\":\"VIEW\"}]}");
    assertThat(roleRes.statusCode()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = "unit-mgr-" + SEQ.incrementAndGet() + "@example.com";
    fx.accountWithEmail(email);
    HrFixture.owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, ?::uuid, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            companyId,
            roleId,
            unitId,
            email);
    return email;
  }
}
