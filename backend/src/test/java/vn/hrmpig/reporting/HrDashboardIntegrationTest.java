package vn.hrmpig.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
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
 * Integration tests for US-48 / UC-29 (HR dashboard metrics, structure breakdowns, birthdays,
 * expiring contracts & documents with BR-23 masking, pending requests, and DataScope isolation).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class HrDashboardIntegrationTest extends IntegrationTestSupport {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final AtomicLong SEQ = new AtomicLong(994_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  private HrFixture fx;
  private LocalDate today;
  private String currentMonth;
  private String companyA;
  private String companyB;
  private String salesUnitA;
  private String salesSubUnitA;
  private String techUnitA;
  private String unitB;

  @BeforeEach
  void setupCompanies() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    today = LocalDate.now(VN_ZONE);
    currentMonth = YearMonth.from(today).toString();
    long n = SEQ.incrementAndGet();
    companyA = fx.newCompany("DSH1" + (n % 10000));
    companyB = fx.newCompany("DSH2" + (n % 10000));
    salesUnitA = fx.newUnit(companyA, "KD" + (n % 10000), "Phòng Kinh doanh");
    salesSubUnitA = createChildUnit(companyA, salesUnitA, "KD1" + (n % 10000), "Tổ Bán hàng 1");
    techUnitA = fx.newUnit(companyA, "KT" + (n % 10000), "Phòng Kỹ thuật");
    unitB = fx.newUnit(companyB, "VB" + (n % 10000), "Phòng Vận hành B");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void hrSeesFullCompanyDashboardMetricsWithoutCrossCompanyLeak() {
    LocalDate twoMonthsAgo = today.minusMonths(2).withDayOfMonth(1);
    final LocalDate monthStart = today.withDayOfMonth(1);
    final LocalDate birthdayThisMonth =
        LocalDate.of(1994, today.getMonthValue(), Math.min(today.getDayOfMonth(), 28));
    final LocalDate otherBirthday = LocalDate.of(1992, today.plusMonths(1).getMonthValue(), 15);

    // Company A:
    // 1) Stayer (MALE, FIXED_TERM expiring in 10d, birthday this month, expiring doc in 12d)
    String emp1 =
        createEmployee(
            companyA, salesUnitA, "Nguyễn Văn Một", "MALE", birthdayThisMonth, twoMonthsAgo, null);
    addContract(emp1, "FIXED_TERM", twoMonthsAgo.toString(), today.plusDays(10).toString());
    insertDocFile(companyA, emp1, "CERTIFICATE", "chung-chi-hanh-nghe.pdf", today.plusDays(12));

    // 2) Joiner this month (FEMALE, PROBATION, birthday different month, non-expiring contract 45d)
    String emp2 =
        createEmployee(
            companyA, salesSubUnitA, "Trần Thị Hai", "FEMALE", otherBirthday, monthStart, null);
    addContract(emp2, "PROBATION", monthStart.toString(), today.plusDays(45).toString());

    // 3) Leaver this month (OTHER, no contract) -> opening=3, joined=1, left=1, closing=3
    createEmployee(companyA, techUnitA, "Lê Minh Ba", "OTHER", otherBirthday, twoMonthsAgo, today);
    String emp4Email = "le-ba-" + SEQ.incrementAndGet() + "@example.com";
    String emp4 =
        createEmployeeWithEmail(
            companyA, techUnitA, "Phạm Văn Bốn", "MALE", otherBirthday, twoMonthsAgo, emp4Email);
    addContract(emp4, "FIXED_TERM", twoMonthsAgo.toString(), today.plusDays(20).toString());
    insertPendingRequest(companyA, emp4, emp4Email, techUnitA, "Phạm Văn Bốn");

    // Company B data that MUST NOT leak into Company A dashboard
    String empB =
        createEmployee(
            companyB, unitB, "Người Công Ty B", "FEMALE", birthdayThisMonth, twoMonthsAgo, null);
    addContract(empB, "FIXED_TERM", twoMonthsAgo.toString(), today.plusDays(5).toString());
    insertDocFile(companyB, empB, "CERTIFICATE", "doc-cong-ty-b.pdf", today.plusDays(5));

    ApiClient hrA = fx.userWithRole(companyA, "HR");
    HttpResponse<String> res =
        hrA.get("/api/v1/reports/dashboard?companyId=" + companyA + "&month=" + currentMonth);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);

    JsonNode body = fx.read(res);
    assertThat(body.get("scope").asString()).isEqualTo("COMPANY");
    assertThat(body.get("month").asString()).isEqualTo(currentMonth);
    assertThat(body.get("companyId").asString()).isEqualTo(companyA);

    // opening=3 (emp1, emp3, emp3Linked), joined=1 (emp2), left=1 (emp3), closing=3
    JsonNode kpis = body.get("kpis");
    assertThat(kpis.get("opening").asLong()).isEqualTo(3);
    assertThat(kpis.get("joined").asLong()).isEqualTo(1);
    assertThat(kpis.get("left").asLong()).isEqualTo(1);
    assertThat(kpis.get("closing").asLong()).isEqualTo(3);
    assertThat(kpis.get("turnoverRatePct").asDouble()).isEqualTo(33.33);

    // Gender breakdown among closing (emp1 MALE, emp2 FEMALE, emp3Linked MALE)
    assertThat(body.get("genderBreakdown").get("male").asLong()).isEqualTo(2);
    assertThat(body.get("genderBreakdown").get("female").asLong()).isEqualTo(1);
    assertThat(body.get("genderBreakdown").get("other").asLong()).isZero();

    // Unit breakdown includes Company A units only
    assertThat(body.get("unitBreakdown"))
        .extracting(n -> n.get("unitId").asString())
        .containsExactlyInAnyOrder(salesUnitA, salesSubUnitA, techUnitA)
        .doesNotContain(unitB);

    // Expiring contracts (emp1 10d, emp4 20d; excludes emp2 45d and empB)
    assertThat(body.get("expiringContracts").get("totalCount").asLong()).isEqualTo(2);
    assertThat(body.get("expiringContracts").get("items"))
        .extracting(n -> n.get("employeeId").asString())
        .containsExactly(emp1, emp4);

    // Expiring documents (only Company A's cert)
    assertThat(body.get("expiringDocuments").get("accessible").asBoolean()).isTrue();
    assertThat(body.get("expiringDocuments").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("expiringDocuments").get("items").get(0).get("originalName").asString())
        .isEqualTo("chung-chi-hanh-nghe.pdf");

    // Birthdays in currentMonth (only emp1 in Company A)
    assertThat(body.get("birthdays").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("birthdays").get("items").get(0).get("employeeId").asString())
        .isEqualTo(emp1);

    // Pending requests in Company A
    assertThat(body.get("pendingRequests").get("accessible").asBoolean()).isTrue();
    assertThat(body.get("pendingRequests").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("pendingRequests").get("items").get(0).get("employeeId").asString())
        .isEqualTo(emp4);

    // 6-month trend ends at currentMonth with identical KPI counts and no Company B leak
    JsonNode trend = body.get("monthlyTrend");
    assertThat(trend).hasSize(6);
    assertThat(trend.get(0).get("month").asString())
        .isEqualTo(YearMonth.from(today).minusMonths(5).toString());
    JsonNode latestTrend = trend.get(5);
    assertThat(latestTrend.get("month").asString()).isEqualTo(currentMonth);
    assertThat(latestTrend.get("opening").asLong()).isEqualTo(3);
    assertThat(latestTrend.get("joined").asLong()).isEqualTo(1);
    assertThat(latestTrend.get("left").asLong()).isEqualTo(1);
    assertThat(latestTrend.get("closing").asLong()).isEqualTo(3);
    assertThat(latestTrend.get("turnoverRatePct").asDouble()).isEqualTo(33.33);
  }

  @Test
  void unitManagerSeesOnlyOwnSubtreeAndCannotFilterOutsideUnit() {
    LocalDate twoMonthsAgo = today.minusMonths(2).withDayOfMonth(1);
    LocalDate birthdayThisMonth =
        LocalDate.of(1993, today.getMonthValue(), Math.min(today.getDayOfMonth(), 28));

    String salesEmpEmail = "sales-emp-" + SEQ.incrementAndGet() + "@example.com";
    String salesEmp =
        createEmployeeWithEmail(
            companyA,
            salesSubUnitA,
            "Nhân sự Kinh doanh",
            "FEMALE",
            birthdayThisMonth,
            twoMonthsAgo,
            salesEmpEmail);
    addContract(salesEmp, "FIXED_TERM", twoMonthsAgo.toString(), today.plusDays(7).toString());
    insertDocFile(companyA, salesEmp, "CERTIFICATE", "sales-cert.pdf", today.plusDays(7));
    insertPendingRequest(companyA, salesEmp, salesEmpEmail, salesSubUnitA, "Nhân sự Kinh doanh");

    String techEmpEmail = "tech-emp-" + SEQ.incrementAndGet() + "@example.com";
    String techEmp =
        createEmployeeWithEmail(
            companyA,
            techUnitA,
            "Nhân sự Kỹ thuật",
            "MALE",
            birthdayThisMonth,
            twoMonthsAgo,
            techEmpEmail);
    addContract(techEmp, "FIXED_TERM", twoMonthsAgo.toString(), today.plusDays(8).toString());
    insertPendingRequest(companyA, techEmp, techEmpEmail, techUnitA, "Nhân sự Kỹ thuật");

    // Manager scoped to salesUnitA (parent of salesSubUnitA), with REPORTS:VIEW & REQUESTS:VIEW, NO
    // DOCUMENTS:VIEW
    String managerEmail = createUnitManager(companyA, salesUnitA);
    ApiClient manager = fx.login(managerEmail);

    HttpResponse<String> res =
        manager.get("/api/v1/reports/dashboard?companyId=" + companyA + "&month=" + currentMonth);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode body = fx.read(res);
    assertThat(body.get("scope").asString()).isEqualTo("UNIT");
    assertThat(body.get("kpis").get("closing").asLong()).isEqualTo(1);
    assertThat(body.get("expiringContracts").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("expiringContracts").get("items").get(0).get("employeeId").asString())
        .isEqualTo(salesEmp);
    assertThat(body.get("birthdays").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("birthdays").get("items").get(0).get("employeeId").asString())
        .isEqualTo(salesEmp);
    assertThat(body.get("monthlyTrend")).hasSize(6);
    assertThat(body.get("monthlyTrend").get(5).get("closing").asLong()).isEqualTo(1);
    assertThat(body.get("pendingRequests").get("accessible").asBoolean()).isTrue();
    assertThat(body.get("pendingRequests").get("totalCount").asLong()).isEqualTo(1);
    assertThat(body.get("pendingRequests").get("items").get(0).get("employeeId").asString())
        .isEqualTo(salesEmp);

    // Without DOCUMENTS:VIEW, expiringDocuments is not accessible
    assertThat(body.get("expiringDocuments").get("accessible").asBoolean()).isFalse();
    assertThat(body.get("expiringDocuments").get("totalCount").asLong()).isZero();
    assertThat(body.get("expiringDocuments").get("items")).isEmpty();

    // Filtering by techUnitA outside manager's unit scope -> 403 FORBIDDEN
    assertThat(
            manager
                .get(
                    "/api/v1/reports/dashboard?companyId="
                        + companyA
                        + "&unitId="
                        + techUnitA
                        + "&month="
                        + currentMonth)
                .statusCode())
        .isEqualTo(403);
  }

  @Test
  void rejectsUnauthenticatedUnauthorizedAndCrossCompanyCallers() {
    // 1. Unauthenticated -> 401
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/reports/dashboard").statusCode()).isEqualTo(401);
    }

    // 2. EMPLOYEE ("Nhân viên", lacks REPORTS:VIEW) -> 403
    ApiClient employee = fx.userWithRole(companyA, "Nhân viên");
    assertThat(employee.get("/api/v1/reports/dashboard?companyId=" + companyA).statusCode())
        .isEqualTo(403);

    // 3. HR of company A requesting company B -> 403
    ApiClient hrA = fx.userWithRole(companyA, "HR");
    assertThat(hrA.get("/api/v1/reports/dashboard?companyId=" + companyB).statusCode())
        .isEqualTo(403);
  }

  @Test
  void masksSensitiveExpiringDocumentNamesWithoutSensitiveRight() {
    LocalDate twoMonthsAgo = today.minusMonths(2).withDayOfMonth(1);
    String emp =
        createEmployee(
            companyA,
            salesUnitA,
            "Nhân sự Giấy tờ",
            "MALE",
            LocalDate.of(1990, 1, 10),
            twoMonthsAgo,
            null);
    insertDocFile(companyA, emp, "CCCD_SCAN", "cccd-mat-truoc-bi-mat.pdf", today.plusDays(10));
    insertDocFile(companyA, emp, "CERTIFICATE", "chung-chi-java.pdf", today.plusDays(15));

    String viewerEmail = createDocumentViewerWithoutSensitive(companyA);
    ApiClient viewer = fx.login(viewerEmail);

    HttpResponse<String> res =
        viewer.get("/api/v1/reports/dashboard?companyId=" + companyA + "&month=" + currentMonth);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode docs = fx.read(res).get("expiringDocuments");
    assertThat(docs.get("accessible").asBoolean()).isTrue();
    assertThat(docs.get("totalCount").asLong()).isEqualTo(2);

    JsonNode sensitiveItem = docs.get("items").get(0);
    assertThat(sensitiveItem.get("sensitive").asBoolean()).isTrue();
    assertThat(sensitiveItem.get("canAccess").asBoolean()).isFalse();
    assertThat(sensitiveItem.get("originalName").asString())
        .isEqualTo("Đã ẩn (dữ liệu nhạy cảm)")
        .doesNotContain("cccd-mat-truoc-bi-mat.pdf");

    JsonNode normalItem = docs.get("items").get(1);
    assertThat(normalItem.get("sensitive").asBoolean()).isFalse();
    assertThat(normalItem.get("canAccess").asBoolean()).isTrue();
    assertThat(normalItem.get("originalName").asString()).isEqualTo("chung-chi-java.pdf");
  }

  @Test
  void returnsZeroMetricsForEmptyCompany() {
    ApiClient hrA = fx.userWithRole(companyA, "HR");
    HttpResponse<String> res =
        hrA.get("/api/v1/reports/dashboard?companyId=" + companyA + "&month=" + currentMonth);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);

    JsonNode body = fx.read(res);
    assertThat(body.get("kpis").get("opening").asLong()).isZero();
    assertThat(body.get("kpis").get("joined").asLong()).isZero();
    assertThat(body.get("kpis").get("left").asLong()).isZero();
    assertThat(body.get("kpis").get("closing").asLong()).isZero();
    assertThat(body.get("kpis").get("turnoverRatePct").asDouble()).isEqualTo(0.0);
    assertThat(body.get("unitBreakdown")).isEmpty();
    assertThat(body.get("genderBreakdown").get("male").asLong()).isZero();
    assertThat(body.get("contractBreakdown").get("noContract").asLong()).isZero();
    assertThat(body.get("expiringContracts").get("totalCount").asLong()).isZero();
    assertThat(body.get("expiringContracts").get("items")).isEmpty();
    assertThat(body.get("expiringDocuments").get("totalCount").asLong()).isZero();
    assertThat(body.get("expiringDocuments").get("items")).isEmpty();
    assertThat(body.get("birthdays").get("totalCount").asLong()).isZero();
    assertThat(body.get("birthdays").get("items")).isEmpty();
    assertThat(body.get("pendingRequests").get("totalCount").asLong()).isZero();
    assertThat(body.get("pendingRequests").get("items")).isEmpty();
  }

  private String createChildUnit(String companyId, String parentId, String code, String name) {
    HttpResponse<String> created =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/units",
                "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\",\"parentId\":\"%s\"}"
                    .formatted(code, name, parentId));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private String createEmployee(
      String companyId,
      String unitId,
      String fullName,
      String gender,
      LocalDate dob,
      LocalDate hireDate,
      LocalDate leavingOn) {
    return createEmployeeWithEmail(
        companyId, unitId, fullName, gender, dob, hireDate, HrFixture.email(), leavingOn);
  }

  private String createEmployeeWithEmail(
      String companyId,
      String unitId,
      String fullName,
      String gender,
      LocalDate dob,
      LocalDate hireDate,
      String email) {
    fx.accountWithEmail(email);
    return createEmployeeWithEmail(companyId, unitId, fullName, gender, dob, hireDate, email, null);
  }

  private String createEmployeeWithEmail(
      String companyId,
      String unitId,
      String fullName,
      String gender,
      LocalDate dob,
      LocalDate hireDate,
      String email,
      LocalDate leavingOn) {
    Map<String, Object> body =
        new LinkedHashMap<>(HrFixture.profile(companyId, unitId, HrFixture.nationalId(), email));
    body.put("fullName", fullName);
    body.put("gender", gender);
    body.put("dateOfBirth", dob.toString());
    body.put("hireDate", hireDate.toString());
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

  private void insertDocFile(
      String companyId,
      String employeeId,
      String docTypeCode,
      String fileName,
      LocalDate expiresAt) {
    JsonNode docTypes = fx.read(fx.admin().get("/api/v1/document-types?companyId=" + companyId));
    String docTypeId = null;
    for (JsonNode dt : docTypes) {
      if (docTypeCode.equals(dt.get("code").asString())) {
        docTypeId = dt.get("id").asString();
        break;
      }
    }
    assertThat(docTypeId).isNotNull();
    HrFixture.owner()
        .update(
            "insert into doc_file (id, group_id, company_id, employee_id, doc_type_id,"
                + " storage_bucket, storage_key, original_name, content_type, size_bytes,"
                + " expires_at, expiry_notified_at, uploaded_by, uploaded_at, created_at,"
                + " updated_at, version) values (?, ?, ?::uuid, ?::uuid, ?::uuid, 'test-bucket',"
                + " ?, ?, 'application/pdf', 1024, ?, now(), ?, now(), now(), now(), 0)",
            UUID.randomUUID(),
            organization.groupId(),
            companyId,
            employeeId,
            docTypeId,
            "key-" + SEQ.incrementAndGet(),
            fileName,
            expiresAt,
            UUID.randomUUID());
  }

  private void insertPendingRequest(
      String companyId,
      String employeeId,
      String accountEmail,
      String unitId,
      String submitterName) {
    UUID requestTypeId =
        HrFixture.owner()
            .queryForObject(
                "select id from wf_request_type where company_id = ?::uuid limit 1",
                UUID.class,
                companyId);
    UUID accountId =
        HrFixture.owner()
            .queryForObject("select id from iam_account where email = ?", UUID.class, accountEmail);
    HrFixture.owner()
        .update(
            "insert into wf_request (id, group_id, company_id, request_type_id, type_name,"
                + " template_code, submitter_employee_id, submitter_account_id, submitter_unit_id,"
                + " submitter_name, status, current_step, from_date, to_date, submitted_at,"
                + " created_at, updated_at, version) values (?, ?, ?::uuid, ?, 'Nghỉ phép năm',"
                + " 'ANNUAL_LEAVE', ?::uuid, ?, ?::uuid, ?, 'PENDING', 1, ?, ?, now(), now(),"
                + " now(), 0)",
            UUID.randomUUID(),
            organization.groupId(),
            companyId,
            requestTypeId,
            employeeId,
            accountId,
            unitId,
            submitterName,
            today.plusDays(1),
            today.plusDays(2));
  }

  private String createUnitManager(String companyId, String unitId) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                "{\"name\":\"UnitDashMgr-"
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\"UNIT\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"REPORTS\",\"action\":\"VIEW\"},"
                    + "{\"feature\":\"REQUESTS\",\"action\":\"VIEW\"},"
                    + "{\"feature\":\"REQUESTS\",\"action\":\"APPROVE\"}]}");
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = "unit-dash-mgr-" + SEQ.incrementAndGet() + "@example.com";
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

  private String createDocumentViewerWithoutSensitive(String companyId) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                "{\"name\":\"DocViewer-"
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\"COMPANY\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"REPORTS\",\"action\":\"VIEW\"},"
                    + "{\"feature\":\"DOCUMENTS\",\"action\":\"VIEW\"}]}");
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = "doc-viewer-" + SEQ.incrementAndGet() + "@example.com";
    fx.accountWithEmail(email);
    HrFixture.owner()
        .update(
            "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
                + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
                + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
            UUID.randomUUID().toString(),
            organization.groupId(),
            companyId,
            roleId,
            email);
    return email;
  }
}
