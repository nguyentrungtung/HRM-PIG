package vn.hrmpig.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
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
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.tenant.CurrentTenant;
import vn.hrmpig.shared.tenant.TenantContext;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-19 (TASK-032): shifts, weekly days off, holidays, shift assignments, and facade queries. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AttendanceScheduleIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "att-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(800_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private AttendanceFacade attendance;
  @Autowired private CurrentTenant currentTenant;
  @MockitoBean private JavaMailSender mail;

  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private JdbcTemplate owner;

  @BeforeEach
  void setUp() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    admin = login(createAccount(true));
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
    clients.clear();
  }

  @Test
  void resolvesEmployeeShiftOverUnitShiftAndOvernightWorkDate() {
    final String company = createCompany();
    final String warehouse = createUnit(company, "Phòng Kho", null);
    final ApiClient hr = userWithRole(company, "HR");
    final Person empX = createPerson(company, warehouse, "Nguyễn Văn X", "Nhân viên");

    String dayShiftId = createShift(hr, company, "Hành chính", "08:00", "17:00", 60, 15, 15);
    String nightShiftId = createShift(hr, company, "Đêm", "22:00", "06:00", 30, 10, 10);

    // Assign "Hành chính" to Phòng Kho open-ended from 2027-01-01
    HttpResponse<String> unitAssign =
        hr.post(
            "/api/v1/companies/" + company + "/shift-assignments",
            write(
                Map.of(
                    "shiftId",
                    dayShiftId,
                    "targetType",
                    "UNIT",
                    "unitId",
                    warehouse,
                    "fromDate",
                    "2027-01-01")));
    assertThat(unitAssign.statusCode()).as(unitAssign.body()).isEqualTo(201);

    // Assign "Đêm" directly to employee X from 2027-03-01 to 2027-03-31
    HttpResponse<String> empAssign =
        hr.post(
            "/api/v1/companies/" + company + "/shift-assignments",
            write(
                Map.of(
                    "shiftId", nightShiftId,
                    "targetType", "EMPLOYEE",
                    "employeeId", empX.id(),
                    "fromDate", "2027-03-01",
                    "toDate", "2027-03-31")));
    assertThat(empAssign.statusCode()).as(empAssign.body()).isEqualTo(201);

    UUID companyUuid = UUID.fromString(company);
    UUID empUuid = UUID.fromString(empX.id());
    currentTenant.runAs(
        TenantContext.wholeGroup(organization.groupId()),
        () -> {
          // AC2: 2027-02-28 -> Hành chính; 2027-03-02 -> Đêm
          assertThat(attendance.resolveShift(companyUuid, empUuid, LocalDate.of(2027, 2, 28)))
              .map(ShiftSpec::name)
              .contains("Hành chính");
          assertThat(attendance.resolveShift(companyUuid, empUuid, LocalDate.of(2027, 3, 2)))
              .map(ShiftSpec::name)
              .contains("Đêm");

          // AC1: overnight punches 05/03 21:58 and 06/03 06:03 both resolve to 2027-03-05
          assertThat(
                  attendance.resolvePunchWorkDate(
                      companyUuid, empUuid, LocalDateTime.of(2027, 3, 5, 21, 58)))
              .contains(LocalDate.of(2027, 3, 5));
          assertThat(
                  attendance.resolvePunchWorkDate(
                      companyUuid, empUuid, LocalDateTime.of(2027, 3, 6, 6, 3)))
              .contains(LocalDate.of(2027, 3, 5));
        });
  }

  @Test
  void rejectsOverlappingShiftAssignments() {
    String company = createCompany();
    String warehouse = createUnit(company, "Phòng Kho", null);
    ApiClient hr = userWithRole(company, "HR");
    Person empX = createPerson(company, warehouse, "Lê Văn X", "Nhân viên");
    String dayShiftId = createShift(hr, company, "Hành chính", "08:00", "17:00", 60, 15, 15);
    String nightShiftId = createShift(hr, company, "Đêm", "22:00", "06:00", 30, 10, 10);
    String url = "/api/v1/companies/" + company + "/shift-assignments";

    assertThat(
            hr.post(
                    url,
                    write(
                        Map.of(
                            "shiftId", nightShiftId,
                            "targetType", "EMPLOYEE",
                            "employeeId", empX.id(),
                            "fromDate", "2027-03-01",
                            "toDate", "2027-03-31")))
                .statusCode())
        .isEqualTo(201);

    // AC3: overlapping range 15/03-20/03 for same employee -> 422 ATT_SHIFT_ASSIGNMENT_OVERLAP
    HttpResponse<String> overlapEmp =
        hr.post(
            url,
            write(
                Map.of(
                    "shiftId", dayShiftId,
                    "targetType", "EMPLOYEE",
                    "employeeId", empX.id(),
                    "fromDate", "2027-03-15",
                    "toDate", "2027-03-20")));
    assertThat(overlapEmp.statusCode()).as(overlapEmp.body()).isEqualTo(422);
    assertThat(read(overlapEmp).get("code").asString()).isEqualTo("ATT_SHIFT_ASSIGNMENT_OVERLAP");

    // Open-ended unit assignment 2027-03-01..null blocks 2027-04-01..2027-04-30 on same unit
    assertThat(
            hr.post(
                    url,
                    write(
                        Map.of(
                            "shiftId",
                            dayShiftId,
                            "targetType",
                            "UNIT",
                            "unitId",
                            warehouse,
                            "fromDate",
                            "2027-03-01")))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> overlapUnit =
        hr.post(
            url,
            write(
                Map.of(
                    "shiftId", nightShiftId,
                    "targetType", "UNIT",
                    "unitId", warehouse,
                    "fromDate", "2027-04-01",
                    "toDate", "2027-04-30")));
    assertThat(overlapUnit.statusCode()).as(overlapUnit.body()).isEqualTo(422);
    assertThat(read(overlapUnit).get("code").asString()).isEqualTo("ATT_SHIFT_ASSIGNMENT_OVERLAP");
  }

  @Test
  void storesWeeklySessionsWithSaturdayMorningAndRejectsOverlap() {
    List<Map<String, Object>> week = new ArrayList<>();
    for (int dow = 1; dow <= 5; dow++) {
      week.add(Map.of("isoDow", dow, "kind", "MORNING", "start", "08:30", "end", "12:00"));
      week.add(Map.of("isoDow", dow, "kind", "AFTERNOON", "start", "13:30", "end", "17:30"));
    }
    week.add(Map.of("isoDow", 6, "kind", "MORNING", "start", "08:30", "end", "12:00"));
    Map<String, Object> body = new HashMap<>();
    body.put("name", "Hành chính T7 sáng");
    body.put("startTime", "08:30");
    body.put("endTime", "17:30");
    body.put("breakMinutes", 90);
    body.put("lateGraceMinutes", 0);
    body.put("earlyLeaveGraceMinutes", 0);
    body.put("sessions", week);
    final String company = createCompany();
    final ApiClient hr = userWithRole(company, "HR");
    final String shiftsUrl = "/api/v1/companies/" + company + "/shifts";

    HttpResponse<String> created = hr.post(shiftsUrl, write(body));

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    HttpResponse<String> listed = hr.get(shiftsUrl);
    JsonNode shift = read(listed).get(0);
    assertThat(shift.get("sessions").size()).isEqualTo(11);
    assertThat(shift.get("sessions").toString())
        .contains("\"isoDow\":6")
        .doesNotContain("\"isoDow\":7");

    body.put("name", "Ca chồng giờ");
    body.put(
        "sessions",
        List.of(
            Map.of("isoDow", 1, "kind", "MORNING", "start", "08:00", "end", "12:30"),
            Map.of("isoDow", 1, "kind", "AFTERNOON", "start", "12:00", "end", "17:00")));
    HttpResponse<String> overlap = hr.post(shiftsUrl, write(body));
    assertThat(overlap.statusCode()).as(overlap.body()).isEqualTo(422);
    assertThat(read(overlap).get("code").asString()).isEqualTo("ATT_SHIFT_SESSION_INVALID");
  }

  @Test
  void validatesShiftConstraintsAndBlocksDeletingAssignedShift() {
    String company = createCompany();
    String unit = createUnit(company, "Phòng Sản xuất", null);
    ApiClient hr = userWithRole(company, "HR");
    String shiftsUrl = "/api/v1/companies/" + company + "/shifts";

    // UC-11 E1: startTime == endTime -> 422 ATT_SHIFT_ZERO_DURATION
    HttpResponse<String> zeroDuration =
        hr.post(
            shiftsUrl,
            write(
                Map.of(
                    "name",
                    "Ca lỗi",
                    "startTime",
                    "08:00",
                    "endTime",
                    "08:00",
                    "breakMinutes",
                    0,
                    "lateGraceMinutes",
                    0,
                    "earlyLeaveGraceMinutes",
                    0)));
    assertThat(zeroDuration.statusCode()).isEqualTo(422);
    assertThat(read(zeroDuration).get("code").asString()).isEqualTo("ATT_SHIFT_ZERO_DURATION");

    // Break >= shift duration -> 422 ATT_SHIFT_BREAK_TOO_LONG
    HttpResponse<String> longBreak =
        hr.post(
            shiftsUrl,
            write(
                Map.of(
                    "name",
                    "Nghỉ quá dài",
                    "startTime",
                    "08:00",
                    "endTime",
                    "12:00",
                    "breakMinutes",
                    240,
                    "lateGraceMinutes",
                    0,
                    "earlyLeaveGraceMinutes",
                    0)));
    assertThat(longBreak.statusCode()).isEqualTo(422);
    assertThat(read(longBreak).get("code").asString()).isEqualTo("ATT_SHIFT_BREAK_TOO_LONG");

    // Grace > 120 -> 400 Bean Validation
    HttpResponse<String> badGrace =
        hr.post(
            shiftsUrl,
            write(
                Map.of(
                    "name",
                    "Dung sai quá lớn",
                    "startTime",
                    "08:00",
                    "endTime",
                    "17:00",
                    "breakMinutes",
                    60,
                    "lateGraceMinutes",
                    121,
                    "earlyLeaveGraceMinutes",
                    0)));
    assertThat(badGrace.statusCode()).isEqualTo(400);

    // Deleting an assigned shift -> 409 ATT_SHIFT_IN_USE
    String shiftId = createShift(hr, company, "Ca chuẩn", "08:00", "17:00", 60, 10, 10);
    assertThat(
            hr.post(
                    "/api/v1/companies/" + company + "/shift-assignments",
                    write(
                        Map.of(
                            "shiftId",
                            shiftId,
                            "targetType",
                            "UNIT",
                            "unitId",
                            unit,
                            "fromDate",
                            "2027-01-01")))
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> deleted = hr.delete("/api/v1/shifts/" + shiftId);
    assertThat(deleted.statusCode()).isEqualTo(409);
    assertThat(read(deleted).get("code").asString()).isEqualTo("ATT_SHIFT_IN_USE");
  }

  @Test
  void savesTheTimesheetRuleAndRefusesInconsistentOnes() {
    final String company = createCompany();
    final String unit = createUnit(company, "Phòng Rule", null);
    final ApiClient hr = userWithRole(company, "HR");
    final ApiClient employee =
        login(createPerson(company, unit, "Nhân viên R", "Nhân viên").email());
    final String url = "/api/v1/companies/" + company + "/attendance-rule";

    // never saved: the defaults, version null, a legend with every code
    JsonNode defaults = read(hr.get(url));
    assertThat(defaults.get("version").isNull()).isTrue();
    assertThat(defaults.get("lateBuckets").toString()).isEqualTo("[10]");
    assertThat(defaults.get("overtimeRateHoliday").asInt()).isEqualTo(300);
    assertThat(defaults.get("legend").get(0).get("code").asString()).isEqualTo("WORK");
    assertThat(defaults.get("legend").get(0).get("symbol").asString()).isEqualTo("X");

    Map<String, Object> body = new HashMap<>();
    body.put("lateBuckets", List.of(10, 5));
    body.put("lateStayFromMinutes", 15);
    body.put("loseSessionAfterMinutes", 120);
    body.put("explainWindowDays", 3);
    body.put("overtimeRateWeekday", 150);
    body.put("overtimeRateWeeklyOff", 200);
    body.put("overtimeRateHoliday", 300);
    body.put("symbols", Map.of("WORK", "+"));
    HttpResponse<String> unordered = hr.put(url, write(body));
    assertThat(unordered.statusCode()).as(unordered.body()).isEqualTo(422);
    assertThat(read(unordered).get("code").asString()).isEqualTo("ATT_RULE_INVALID");

    body.put("lateBuckets", List.of(5, 10));
    body.put("symbols", Map.of("WORK", "V"));
    HttpResponse<String> twice = hr.put(url, write(body));
    assertThat(twice.statusCode()).as(twice.body()).isEqualTo(422);

    body.put("symbols", Map.of("WORK", "+"));
    assertThat(employee.put(url, write(body)).statusCode()).isEqualTo(403);
    HttpResponse<String> saved = hr.put(url, write(body));
    assertThat(saved.statusCode()).as(saved.body()).isEqualTo(200);
    JsonNode rule = read(hr.get(url));
    assertThat(rule.get("version").asLong()).isZero();
    assertThat(rule.get("loseSessionAfterMinutes").asInt()).isEqualTo(120);
    assertThat(rule.get("legend").get(0).get("symbol").asString()).isEqualTo("+");
    assertThat(rule.get("legend").get(0).get("defaultSymbol").asString()).isEqualTo("X");

    // a form opened before the first save carries no version: refused, nothing overwritten
    HttpResponse<String> stale = hr.put(url, write(body));
    assertThat(stale.statusCode()).as(stale.body()).isIn(400, 409);
    body.put("version", 0);
    body.put("loseSessionAfterMinutes", null);
    HttpResponse<String> again = hr.put(url, write(body));
    assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
    assertThat(read(again).get("loseSessionAfterMinutes").isNull()).isTrue();
  }

  @Test
  void hrUpdatesWeeklyDaysOffAndHolidaysAndIsolatesCompanies() {
    final String companyA = createCompany();
    final String companyB = createCompany();
    final String unitA = createUnit(companyA, "Phòng Tổng hợp", null);
    final ApiClient hrA = userWithRole(companyA, "HR");
    Person emp = createPerson(companyA, unitA, "Nhân viên A", "Nhân viên");
    final ApiClient empClient = login(emp.email());

    // HR updates weekly days off to Sunday only [7] (April 2027 has 4 Sundays -> 26 days)
    HttpResponse<String> updatedSchedule =
        hrA.put(
            "/api/v1/companies/" + companyA + "/work-schedule",
            write(Map.of("weeklyDaysOff", List.of(7))));
    assertThat(updatedSchedule.statusCode()).as(updatedSchedule.body()).isEqualTo(200);

    // HR adds 2027-04-30 (Friday) holiday -> April 2027 standard workdays = 30 - 4 - 1 = 25
    HttpResponse<String> holiday =
        hrA.post(
            "/api/v1/companies/" + companyA + "/holidays",
            write(Map.of("holidayDate", "2027-04-30", "name", "Ngày Chiến thắng")));
    assertThat(holiday.statusCode()).as(holiday.body()).isEqualTo(201);

    JsonNode schedule =
        read(hrA.get("/api/v1/companies/" + companyA + "/work-schedule?year=2027&month=4"));
    assertThat(schedule.get("standardWorkdays").asInt()).isEqualTo(25);

    // Default employee has no ATTENDANCE:VIEW (403); granting it dynamically unlocks read only
    assertThat(
            empClient
                .get("/api/v1/companies/" + companyA + "/work-schedule?year=2027&month=4")
                .statusCode())
        .isEqualTo(403);
    String empRoleId = roleId(companyA, "Nhân viên");
    HttpResponse<String> granted =
        admin.put(
            "/api/v1/roles/" + empRoleId,
            write(
                Map.of(
                    "name",
                    "Nhân viên",
                    "scope",
                    "SELF",
                    "viewSensitive",
                    false,
                    "permissions",
                    List.of(Map.of("feature", "ATTENDANCE", "action", "VIEW")),
                    "version",
                    0)));
    assertThat(granted.statusCode()).as(granted.body()).isEqualTo(200);
    assertThat(
            empClient
                .get("/api/v1/companies/" + companyA + "/work-schedule?year=2027&month=4")
                .statusCode())
        .isEqualTo(200);
    assertThat(
            empClient
                .put(
                    "/api/v1/companies/" + companyA + "/work-schedule",
                    write(Map.of("weeklyDaysOff", List.of(6, 7))))
                .statusCode())
        .isEqualTo(403);

    // Cross-company isolation: HR A cannot view or modify Company B
    assertThat(hrA.get("/api/v1/companies/" + companyB + "/shifts").statusCode()).isEqualTo(403);
  }

  // --------------------------------------------------------------------------- helpers

  private record Person(String id, String email) {}

  private String createShift(
      ApiClient hr,
      String companyId,
      String name,
      String startTime,
      String endTime,
      int breakMinutes,
      int lateGrace,
      int earlyGrace) {
    HttpResponse<String> res =
        hr.post(
            "/api/v1/companies/" + companyId + "/shifts",
            write(
                Map.of(
                    "name", name,
                    "startTime", startTime,
                    "endTime", endTime,
                    "breakMinutes", breakMinutes,
                    "lateGraceMinutes", lateGrace,
                    "earlyLeaveGraceMinutes", earlyGrace)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String createAccount(boolean sysAdmin) {
    String email = "att-" + UUID.randomUUID() + "@hrm.local";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (sysAdmin) {
      account.grantSystemAdmin();
    }
    accounts.saveAndFlush(account);
    return email;
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private String createCompany() {
    String code = "A" + UUID.randomUUID().toString().replace("-", "").substring(0, 5).toUpperCase();
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            write(Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", code)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String createUnit(String companyId, String name, String parentId) {
    String code = "U" + UUID.randomUUID().toString().replace("-", "").substring(0, 5).toUpperCase();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", code);
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    body.put("parentId", parentId);
    HttpResponse<String> res = admin.post("/api/v1/companies/" + companyId + "/units", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String roleId(String companyId, String name) {
    for (JsonNode r : read(admin.get("/api/v1/companies/" + companyId + "/roles"))) {
      if (r.get("name").asString().equals(name)) {
        return r.get("id").asString();
      }
    }
    throw new IllegalStateException("Role not found: " + name);
  }

  private void assignRole(String email, String companyId, String roleId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
            + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        roleId,
        email);
  }

  private ApiClient userWithRole(String companyId, String role) {
    String email = createAccount(false);
    assignRole(email, companyId, roleId(companyId, role));
    return login(email);
  }

  private Person createPerson(String companyId, String unitId, String fullName, String role) {
    String email = createAccount(false);
    assignRole(email, companyId, roleId(companyId, role));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1992-04-01");
    body.put("gender", "MALE");
    body.put("nationalId", "%012d".formatted(SEQ.incrementAndGet()));
    body.put("phone", "0912345678");
    body.put("email", email);
    body.put("hireDate", "2024-01-02");
    body.put("jobTitle", role);
    HttpResponse<String> res = admin.post("/api/v1/employees", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return new Person(read(res).get("id").asString(), email);
  }

  private JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  private String write(Object value) {
    return json.writeValueAsString(value);
  }
}
