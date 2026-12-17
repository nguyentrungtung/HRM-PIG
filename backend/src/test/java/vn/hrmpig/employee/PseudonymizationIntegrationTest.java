package vn.hrmpig.employee;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.employee.internal.service.PseudonymizationScheduler;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * US-52 / AC1 / BR-43 (TASK-073): weekly employee pseudonymization job, company retention settings,
 * work/attendance data preservation, and edit guard.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class PseudonymizationIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(912_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private PseudonymizationScheduler scheduler;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String unitId;
  private ApiClient hr;

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    owner = HrFixture.owner();
    String prefix = "P" + HrFixture.suffix().substring(0, 6);
    companyId = fx.newCompany(prefix);
    unitId = fx.newUnit(companyId, "U" + HrFixture.suffix(), "Phòng Nhân sự");
    hr = fx.userWithRole(companyId, "HR");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void pseudonymizesEmployeePastCompanyRetentionAndKeepsWorkData() {
    String email = "psn-ac1-" + SEQ.incrementAndGet() + "@example.com";
    String nationalId = String.format("%012d", SEQ.incrementAndGet());
    String empId =
        createRichEmployee(companyId, unitId, "Nguyễn Văn X", "2010-01-10", nationalId, email);
    String accountEmail = fx.accountWithEmail(email);
    assertThat(accountEmail).isEqualTo(email);
    // Re-link account and mark terminated with leaving_on = 2016-03-01
    String accountId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, email);
    owner.update(
        "update emp_employee set account_id = ?::uuid, status = 'TERMINATED', leaving_on = date"
            + " '2016-03-01', leaving_reason = 'Nghỉ việc' where id = ?::uuid",
        accountId,
        empId);

    // Create contract, attendance punch, timesheet + day
    UUID contractId = UUID.randomUUID();
    owner.update(
        "insert into emp_contract (id, group_id, company_id, employee_id, number, type, start_date,"
            + " end_date, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid, ?,"
            + " 'INDEFINITE', date '2010-01-10', null, now(), now(), 0)",
        contractId.toString(),
        organization.groupId(),
        companyId,
        empId,
        "HD-" + SEQ.incrementAndGet());

    UUID punchId = UUID.randomUUID();
    owner.update(
        "insert into att_punch (id, group_id, company_id, employee_id, punched_at, work_date,"
            + " source, created_at) values (?::uuid, ?, ?::uuid, ?::uuid, timestamptz"
            + " '2016-02-15T01:30:00Z', date '2016-02-15', 'WEB', now())",
        punchId.toString(),
        organization.groupId(),
        companyId,
        empId);

    UUID tsId = UUID.randomUUID();
    owner.update(
        "insert into att_timesheet (id, group_id, company_id, month, status, created_at,"
            + " updated_at, version) values (?::uuid, ?, ?::uuid, date '2016-02-01', 'CLOSED',"
            + " now(), now(), 0)",
        tsId.toString(),
        organization.groupId(),
        companyId);
    owner.update(
        "insert into att_timesheet_day (id, group_id, company_id, timesheet_id, employee_id,"
            + " work_date, symbol, standard_units, work_units, absent_units) values (?::uuid, ?,"
            + " ?::uuid, ?::uuid, ?::uuid, date '2016-02-15', 'X', 1.00, 1.00, 0.00)",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        tsId.toString(),
        empId);

    int count = scheduler.pseudonymizeDue(LocalDate.of(2026, 3, 2));
    assertThat(count).isGreaterThanOrEqualTo(1);

    Map<String, Object> row =
        owner.queryForMap(
            "select pseudonym, pseudonymized_at, full_name, date_of_birth, phone, email, address,"
                + " bank_name, account_id, national_id_hash from emp_employee where id = ?::uuid",
            empId);
    String psn = (String) row.get("pseudonym");
    assertThat(psn).startsWith("PSN-").hasSize(16);
    assertThat(row.get("pseudonymized_at")).isNotNull();
    assertThat(row.get("full_name")).isEqualTo(psn);
    assertThat(row.get("date_of_birth")).isNull();
    assertThat(row.get("phone")).isEqualTo(psn);
    assertThat(row.get("email")).isEqualTo(psn.toLowerCase() + "@pseudonym.local");
    assertThat(row.get("address")).isEqualTo(psn);
    assertThat(row.get("bank_name")).isNull();
    assertThat(row.get("account_id")).isNull();
    assertThat(row.get("national_id_hash")).isEqualTo(psn);

    Integer depCount =
        owner.queryForObject(
            "select count(*) from emp_dependent where employee_id = ?::uuid", Integer.class, empId);
    assertThat(depCount).isZero();

    Map<String, Object> reidRow =
        owner.queryForMap(
            "select pseudonym, key_version, payload_enc from emp_reidentification where employee_id"
                + " = ?::uuid",
            empId);
    assertThat(reidRow.get("pseudonym")).isEqualTo(psn);
    assertThat(reidRow.get("key_version")).isEqualTo(1);
    byte[] payloadEnc = (byte[]) reidRow.get("payload_enc");
    assertThat(new String(payloadEnc, StandardCharsets.ISO_8859_1))
        .doesNotContain("Nguyễn Văn X")
        .doesNotContain(nationalId);

    // Work history / contracts / attendance remain intact
    assertThat(
            owner.queryForObject(
                "select count(*) from emp_contract where id = ?::uuid",
                Integer.class,
                contractId.toString()))
        .isEqualTo(1);
    assertThat(
            owner.queryForObject(
                "select count(*) from att_punch where id = ?::uuid",
                Integer.class,
                punchId.toString()))
        .isEqualTo(1);
    assertThat(
            owner.queryForObject(
                "select count(*) from att_timesheet_day where timesheet_id = ?::uuid and"
                    + " employee_id = ?::uuid",
                Integer.class,
                tsId.toString(),
                empId))
        .isEqualTo(1);

    // Audit log recorded
    List<String> auditActions =
        owner.queryForList(
            "select action || ':' || array_to_string(fields, ',') from audit_log"
                + " where entity_type = 'EMPLOYEE' and entity_id = ?::uuid order by occurred_at",
            String.class,
            empId);
    assertThat(auditActions).anyMatch(a -> a.equals("UPDATE:PSEUDONYM"));

    // API returns sentinel dateOfBirth + pseudonym + pseudonymizedAt
    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + empId));
    assertThat(detail.get("pseudonym").asString()).isEqualTo(psn);
    assertThat(detail.get("pseudonymizedAt").isNull()).isFalse();
    assertThat(detail.get("dateOfBirth").asString()).isEqualTo("1900-01-01");
    assertThat(detail.get("fullName").asString()).isEqualTo(psn);

    // Also visible under TERMINATED filter in list
    JsonNode list =
        fx.read(hr.get("/api/v1/employees?companyId=" + companyId + "&status=TERMINATED"));
    assertThat(list.get("content").toString()).contains(psn);
  }

  @Test
  void respectsCompanyRetentionBoundaryAndIsIdempotent() {
    LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    // Exact 10y boundary in default company -> NOT pseudonymized
    final String exactEmp =
        createSimpleEmployee(companyId, unitId, "2005-01-01", "TERMINATED", today.minusYears(10));
    // Active employee -> NOT pseudonymized
    final String activeEmp = createSimpleEmployee(companyId, unitId, "2005-01-01", "ACTIVE", null);
    // Terminated without leaving_on -> NOT pseudonymized
    final String noLeaveDateEmp =
        createSimpleEmployee(companyId, unitId, "2005-01-01", "TERMINATED", null);

    // Company B configured with 5 years
    String companyB = fx.newCompany("PB" + HrFixture.suffix().substring(0, 6));
    String unitB = fx.newUnit(companyB, "UB" + HrFixture.suffix(), "Phòng B");
    JsonNode settingsB =
        fx.read(fx.admin().get("/api/v1/companies/" + companyB + "/privacy-settings"));
    long versionB = settingsB.get("version").asLong();
    HttpResponse<String> putB =
        fx.admin()
            .put(
                "/api/v1/companies/" + companyB + "/privacy-settings",
                fx.write(Map.of("pseudonymizeAfterYears", 5, "version", versionB)));
    assertThat(putB.statusCode()).isEqualTo(200);

    final String pastB =
        createSimpleEmployee(
            companyB, unitB, "2010-01-01", "TERMINATED", today.minusYears(5).minusDays(1));
    final String boundaryB =
        createSimpleEmployee(companyB, unitB, "2010-01-01", "TERMINATED", today.minusYears(5));

    // Call scheduledRun() directly to verify @Scheduled entry point + TransactionTemplate (LESSONS
    // #36)
    scheduler.scheduledRun();

    assertThat(pseudonymOf(exactEmp)).isNull();
    assertThat(pseudonymOf(activeEmp)).isNull();
    assertThat(pseudonymOf(noLeaveDateEmp)).isNull();
    assertThat(pseudonymOf(boundaryB)).isNull();

    String psnB = pseudonymOf(pastB);
    assertThat(psnB).startsWith("PSN-");

    // Second run is idempotent: returns 0 and keeps the same PSN
    int secondRun = scheduler.pseudonymizeDue(today);
    assertThat(secondRun).isZero();
    assertThat(pseudonymOf(pastB)).isEqualTo(psnB);
    assertThat(
            owner.queryForObject(
                "select count(*) from emp_reidentification where employee_id = ?::uuid",
                Integer.class,
                pastB))
        .isEqualTo(1);
  }

  @Test
  void rejectsEditsToPseudonymizedEmployee() {
    String email = "psn-edit-" + SEQ.incrementAndGet() + "@example.com";
    String nationalId = String.format("%012d", SEQ.incrementAndGet());
    String empId =
        createRichEmployee(companyId, unitId, "Trần Văn Sửa", "2010-01-10", nationalId, email);
    owner.update(
        "update emp_employee set status = 'TERMINATED', leaving_on = date '2015-01-01',"
            + " leaving_reason = 'Nghỉ' where id = ?::uuid",
        empId);

    scheduler.pseudonymizeDue(LocalDate.of(2026, 3, 2));

    JsonNode detail = fx.read(hr.get("/api/v1/employees/" + empId));
    long version = detail.get("version").asLong();

    Map<String, Object> body =
        HrFixture.profile(
            companyId,
            unitId,
            String.format("%012d", SEQ.incrementAndGet()),
            "new-" + SEQ.incrementAndGet() + "@example.com");
    body.put("version", version);

    HttpResponse<String> updateResp = hr.put("/api/v1/employees/" + empId, fx.write(body));
    assertThat(updateResp.statusCode()).isEqualTo(409);
    assertThat(updateResp.body()).contains("EMPLOYEE_PSEUDONYMIZED");

    HttpResponse<String> leaveResp =
        hr.put(
            "/api/v1/employees/" + empId + "/leaving",
            fx.write(Map.of("lastDay", "2026-04-30", "reason", "Lý do")));
    assertThat(leaveResp.statusCode()).isEqualTo(409);
    assertThat(leaveResp.body()).contains("EMPLOYEE_PSEUDONYMIZED");
  }

  @Test
  void managesCompanyPrivacySettingsWithBounds() {
    JsonNode initial = fx.read(hr.get("/api/v1/companies/" + companyId + "/privacy-settings"));
    assertThat(initial.get("pseudonymizeAfterYears").asInt()).isEqualTo(10);
    long v0 = initial.get("version").asLong();

    assertThat(
            hr.put(
                    "/api/v1/companies/" + companyId + "/privacy-settings",
                    fx.write(Map.of("pseudonymizeAfterYears", 0, "version", v0)))
                .statusCode())
        .isEqualTo(400);
    assertThat(
            hr.put(
                    "/api/v1/companies/" + companyId + "/privacy-settings",
                    fx.write(Map.of("pseudonymizeAfterYears", 101, "version", v0)))
                .statusCode())
        .isEqualTo(400);

    HttpResponse<String> minOk =
        hr.put(
            "/api/v1/companies/" + companyId + "/privacy-settings",
            fx.write(Map.of("pseudonymizeAfterYears", 1, "version", v0)));
    assertThat(minOk.statusCode()).isEqualTo(200);
    long v1 = fx.read(minOk).get("version").asLong();

    HttpResponse<String> ok15 =
        hr.put(
            "/api/v1/companies/" + companyId + "/privacy-settings",
            fx.write(Map.of("pseudonymizeAfterYears", 15, "version", v1)));
    assertThat(ok15.statusCode()).isEqualTo(200);
    assertThat(fx.read(ok15).get("pseudonymizeAfterYears").asInt()).isEqualTo(15);

    // Other company returns 404 for HR of company A
    String companyB = fx.newCompany("PC" + HrFixture.suffix().substring(0, 6));
    assertThat(hr.get("/api/v1/companies/" + companyB + "/privacy-settings").statusCode())
        .isEqualTo(404);
  }

  private String createRichEmployee(
      String compId,
      String targetUnitId,
      String fullName,
      String hireDate,
      String nationalId,
      String email) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", compId);
    body.put("unitId", targetUnitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1988-05-15");
    body.put("gender", "MALE");
    body.put("nationalId", nationalId);
    body.put("phone", "0912345678");
    body.put("email", email);
    body.put("hireDate", hireDate);
    body.put("jobTitle", "Kỹ sư");
    body.put("address", "123 Lê Lợi, Q1");
    body.put("taxCode", "8001234567");
    body.put("socialInsuranceNo", "7912345678");
    body.put("bankAccount", "1903123456789");
    body.put("bankName", "Techcombank");
    body.put(
        "emergencyContact",
        Map.of("name", "Nguyễn Thị Y", "relation", "Vợ", "phone", "0987654321"));
    body.put(
        "dependents",
        List.of(
            Map.of(
                "fullName",
                "Nguyễn Bé Z",
                "relation",
                "Con",
                "dateOfBirth",
                "2014-06-01",
                "taxCode",
                "8009998887")));

    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private String createSimpleEmployee(
      String compId, String targetUnitId, String hireDate, String status, LocalDate leavingOn) {
    String email = "psn-" + SEQ.incrementAndGet() + "@example.com";
    String nationalId = String.format("%012d", SEQ.incrementAndGet());
    Map<String, Object> body = HrFixture.profile(compId, targetUnitId, nationalId, email);
    body.put("hireDate", hireDate);
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String empId = fx.read(created).get("id").asString();
    if (!"ACTIVE".equals(status) || leavingOn != null) {
      owner.update(
          "update emp_employee set status = ?, leaving_on = ?, leaving_reason = ? where id ="
              + " ?::uuid",
          status,
          leavingOn,
          leavingOn == null ? null : "Nghỉ việc",
          empId);
    }
    return empId;
  }

  private String pseudonymOf(String empId) {
    return owner.queryForObject(
        "select pseudonym from emp_employee where id = ?::uuid", String.class, empId);
  }
}
