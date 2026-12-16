package vn.hrmpig.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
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
 * Integration tests for US-51 / UC-31 (audit log lookup, timezone bounds, isolation, SEC-09,
 * SEC-14, SEC-15).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false"
    })
class AuditLogQueryIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(992_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  private HrFixture fx;
  private String companyA;
  private String companyB;
  private String unitA;
  private String unitB;

  @BeforeEach
  void setupCompanies() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    long n = SEQ.incrementAndGet();
    companyA = fx.newCompany("AUD1" + (n % 10000));
    companyB = fx.newCompany("AUD2" + (n % 10000));
    unitA = fx.newUnit(companyA, "UA" + (n % 10000), "Phòng A");
    unitB = fx.newUnit(companyB, "UB" + (n % 10000), "Phòng B");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void filtersSensitiveViewRecordsAndIncludesClientIp() {
    String empX = fx.newEmployee(companyA, unitA);
    String empOther = fx.newEmployee(companyA, unitA);
    ApiClient hrA = fx.userWithRole(companyA, "HR");

    assertThat(hrA.get("/api/v1/employees/" + empX).statusCode()).isEqualTo(200);
    assertThat(hrA.get("/api/v1/employees/" + empOther).statusCode()).isEqualTo(200);

    // Also add a contract for X so we verify employeeId matches CONTRACT records of X too
    HttpResponse<String> contractRes =
        hrA.post(
            "/api/v1/employees/" + empX + "/contracts",
            "{\"number\":\"HD-"
                + SEQ.incrementAndGet()
                + "\",\"type\":\"INDEFINITE\",\"startDate\":\"2024-02-01\"}");
    assertThat(contractRes.statusCode()).isEqualTo(201);

    String auditorEmail = createAuditor(companyA, "COMPANY");
    ApiClient auditor = fx.login(auditorEmail);

    HttpResponse<String> res =
        auditor.get(
            "/api/v1/audit-logs?companyId="
                + companyA
                + "&employeeId="
                + empX
                + "&action=VIEW_SENSITIVE");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);

    JsonNode content = fx.read(res).get("content");
    assertThat(content.size()).isGreaterThanOrEqualTo(1);
    JsonNode viewRow = content.get(0);
    assertThat(viewRow.get("action").asString()).isEqualTo("VIEW_SENSITIVE");
    assertThat(viewRow.get("entityId").asString()).isEqualTo(empX);
    assertThat(viewRow.get("ipAddress").asString()).isNotBlank();
    assertThat(viewRow.get("fieldLabels").toString()).contains("CCCD");
    assertThat(viewRow.get("entityLabel").asString()).contains("Nguyễn Văn An");

    // Filtering without action includes the CONTRACT record for empX as well
    HttpResponse<String> allOfX =
        auditor.get("/api/v1/audit-logs?companyId=" + companyA + "&employeeId=" + empX);
    assertThat(allOfX.statusCode()).isEqualTo(200);
    List<String> types = new java.util.ArrayList<>();
    fx.read(allOfX).get("content").forEach(n -> types.add(n.get("entityType").asString()));
    assertThat(types).contains("EMPLOYEE", "CONTRACT");
  }

  @Test
  void rejectsUnauthorizedAndUnauthenticatedCallers() {
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/audit-logs").statusCode()).isEqualTo(401);
    }

    ApiClient employee = fx.userWithRole(companyA, "Nhân viên");
    assertThat(employee.get("/api/v1/audit-logs").statusCode()).isEqualTo(403);
    assertThat(employee.getBytes("/api/v1/audit-logs/export").statusCode()).isEqualTo(403);

    // BR-42: HR has REPORTS:VIEW but NOT AUDIT_LOGS:VIEW
    ApiClient hr = fx.userWithRole(companyA, "HR");
    assertThat(hr.get("/api/v1/audit-logs").statusCode()).isEqualTo(403);
    assertThat(hr.getBytes("/api/v1/audit-logs/export").statusCode()).isEqualTo(403);
  }

  @Test
  void exportsAuditLogsToExcelAndRecordsAuditEntry() throws IOException {
    String emp = fx.newEmployee(companyA, unitA);
    ApiClient hrA = fx.userWithRole(companyA, "HR");
    assertThat(hrA.get("/api/v1/employees/" + emp).statusCode()).isEqualTo(200);

    String auditorEmail = createAuditor(companyA, "COMPANY");
    ApiClient auditor = fx.login(auditorEmail);

    HttpResponse<byte[]> exported =
        auditor.getBytes("/api/v1/audit-logs/export?companyId=" + companyA);
    assertThat(exported.statusCode()).isEqualTo(200);
    assertThat(exported.headers().firstValue("Content-Type").orElse(""))
        .contains("spreadsheetml.sheet");

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(exported.body()))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(1);
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getPhysicalNumberOfRows()).isGreaterThan(1);
    }

    // Export was recorded in audit_log
    Integer exportLogs =
        HrFixture.owner()
            .queryForObject(
                "select count(*) from audit_log where company_id = ?::uuid and action = 'EXPORT'"
                    + " and entity_type = 'AUDIT_LOG'",
                Integer.class,
                companyA);
    assertThat(exportLogs).isGreaterThanOrEqualTo(1);
  }

  @Test
  void rejectsDateRangeWiderThanTwelveMonths() {
    String auditorEmail = createAuditor(companyA, "COMPANY");
    ApiClient auditor = fx.login(auditorEmail);

    HttpResponse<String> tooWide = auditor.get("/api/v1/audit-logs?from=2025-01-01&to=2026-01-02");
    assertThat(tooWide.statusCode()).isEqualTo(422);
    assertThat(fx.read(tooWide).get("code").asString()).isEqualTo("REPORTING_DATE_RANGE_TOO_WIDE");

    HttpResponse<byte[]> exportTooWide =
        auditor.getBytes("/api/v1/audit-logs/export?from=2025-01-01&to=2026-01-02");
    assertThat(exportTooWide.statusCode()).isEqualTo(422);

    HttpResponse<String> exactTwelveMonths =
        auditor.get("/api/v1/audit-logs?from=2025-01-01&to=2026-01-01");
    assertThat(exactTwelveMonths.statusCode()).isEqualTo(200);
  }

  @Test
  void isolatesCompaniesAndRecordsViewAuditAfterQuery() {
    String empA = fx.newEmployee(companyA, unitA);
    String empB = fx.newEmployee(companyB, unitB);

    // Whole-group auditor performs a whole-group audit view -> writes company_id = NULL row
    String groupAuditorEmail = createAuditor(companyA, "GROUP");
    ApiClient groupAuditor = fx.login(groupAuditorEmail);
    assertThat(groupAuditor.get("/api/v1/audit-logs").statusCode()).isEqualTo(200);

    Integer nullCompanyLogs =
        HrFixture.owner()
            .queryForObject(
                "select count(*) from audit_log where company_id is null and action = 'VIEW'"
                    + " and entity_type = 'AUDIT_LOG'",
                Integer.class);
    assertThat(nullCompanyLogs).isGreaterThanOrEqualTo(1);

    // Company-A auditor must NOT see companyB logs or company_id IS NULL logs, and self-audit VIEW
    // is recorded AFTER the query (so the first query result doesn't contain its own VIEW row)
    String firstCompanyAuditor = createAuditor(companyA, "COMPANY");
    ApiClient auditorA = fx.login(firstCompanyAuditor);
    HttpResponse<String> listRes = auditorA.get("/api/v1/audit-logs?size=100");
    assertThat(listRes.statusCode()).isEqualTo(200);

    List<String> returnedEntities = new java.util.ArrayList<>();
    List<String> returnedCompanies = new java.util.ArrayList<>();
    List<String> returnedActions = new java.util.ArrayList<>();
    fx.read(listRes)
        .get("content")
        .forEach(item -> {
          returnedEntities.add(item.get("entityId").asString());
          returnedCompanies.add(
              item.get("companyId").isNull() ? "NULL" : item.get("companyId").asString());
          returnedActions.add(item.get("action").asString());
        });

    assertThat(returnedEntities).contains(empA).doesNotContain(empB);
    assertThat(returnedCompanies).doesNotContain(companyB, "NULL");
    assertThat(returnedActions).doesNotContain("VIEW"); // current VIEW recorded after query

    // Asking explicitly for companyB -> 403
    assertThat(auditorA.get("/api/v1/audit-logs?companyId=" + companyB).statusCode())
        .isEqualTo(403);

    // Second query sees the VIEW audit from the first query
    HttpResponse<String> secondRes =
        auditorA.get("/api/v1/audit-logs?entityType=AUDIT_LOG&action=VIEW");
    assertThat(secondRes.statusCode()).isEqualTo(200);
    assertThat(fx.read(secondRes).get("content").size()).isGreaterThanOrEqualTo(1);
  }

  @Test
  void recordsRoleChangesAndFiltersByVietnamTimezoneDay() {
    // 1. Trigger a SEC-09 role change in companyA
    HttpResponse<String> roleCreate =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyA + "/roles",
                "{\"name\":\"Kiểm toán "
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\"COMPANY\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"AUDIT_LOGS\",\"action\":\"VIEW\"}]}");
    assertThat(roleCreate.statusCode()).isEqualTo(201);
    String createdRoleId = fx.read(roleCreate).get("id").asString();

    // 2. Insert an entry at 2027-03-04T19:00:00Z (= 2027-03-05 02:00:00+07 Vietnam time)
    UUID vnBoundaryEntity = UUID.randomUUID();
    HrFixture.owner()
        .update(
            "insert into audit_log (id, group_id, company_id, actor_id, actor_email, action,"
                + " entity_type, entity_id, fields, occurred_at, ip_address)"
                + " values (?::uuid, ?, ?::uuid, null, 'system', 'UPDATE', 'EMPLOYEE',"
                + " ?::uuid, array['NATIONAL_ID']::text[], ?, null)",
            UUID.randomUUID().toString(),
            organization.groupId(),
            companyA,
            vnBoundaryEntity.toString(),
            Timestamp.from(Instant.parse("2027-03-04T19:00:00Z")));

    String auditorEmail = createAuditor(companyA, "COMPANY");
    ApiClient auditor = fx.login(auditorEmail);

    // Filter VN day 2027-03-05 -> includes 2027-03-04T19:00:00Z (02:00 VN) & system actor
    HttpResponse<String> vnDay =
        auditor.get(
            "/api/v1/audit-logs?companyId="
                + companyA
                + "&systemOnly=true&from=2027-03-05&to=2027-03-05");
    assertThat(vnDay.statusCode()).isEqualTo(200);
    JsonNode dayContent = fx.read(vnDay).get("content");
    assertThat(dayContent.size()).isEqualTo(1);
    JsonNode row = dayContent.get(0);
    assertThat(row.get("entityId").asString()).isEqualTo(vnBoundaryEntity.toString());
    assertThat(row.get("actorDisplay").asString()).isEqualTo("Hệ thống (tự động)");
    assertThat(row.get("occurredAtDisplay").asString()).isEqualTo("05/03/2027 02:00:00");
    assertThat(row.get("fieldLabels").get(0).asString()).isEqualTo("CCCD");

    // Role change SEC-09 appears under entityType=ROLE
    HttpResponse<String> roleAudit =
        auditor.get("/api/v1/audit-logs?companyId=" + companyA + "&entityType=ROLE");
    assertThat(roleAudit.statusCode()).isEqualTo(200);
    List<String> roleEntityIds = new java.util.ArrayList<>();
    fx.read(roleAudit).get("content").forEach(n -> roleEntityIds.add(n.get("entityId").asString()));
    assertThat(roleEntityIds).contains(createdRoleId);
  }

  private String createAuditor(String companyId, String scope) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                "{\"name\":\"Auditor-"
                    + SEQ.incrementAndGet()
                    + "\",\"scope\":\""
                    + scope
                    + "\",\"viewSensitive\":false,"
                    + "\"permissions\":[{\"feature\":\"AUDIT_LOGS\",\"action\":\"VIEW\"}]}");
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();

    String email = "auditor-" + SEQ.incrementAndGet() + "@example.com";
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
