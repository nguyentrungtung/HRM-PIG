package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * TASK-036 slice 4: the monthly draft from punches, shifts and approved requests (AC1, AC2, AC11,
 * AC15, AC20), hand-set days (AC17), "Tính thử" (AC21), data scope (AC30) and reduced hours (AC29).
 * Lives next to the workflow fixtures because requests feed the timesheet.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class TimesheetIntegrationTest extends IntegrationTestSupport {

  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final String NOVEMBER = "2026-11";

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @MockitoBean private JavaMailSender mail;

  private WorkflowFixture fx;
  private RequestWorld world;
  private JdbcTemplate owner;

  @BeforeEach
  void world() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx = new WorkflowFixture(port, json, accounts, passwordEncoder, organization.groupId(), owner);
    world = new RequestWorld(fx, owner, organization.groupId());
    officeHours();
  }

  @AfterEach
  void logout() {
    fx.close();
  }

  @Test
  void computesTheDraftFromPunchesShiftsAndRequests() {
    punch(world.staff.id(), "2026-11-02T08:35", "2026-11-02T17:31");
    punch(world.staff.id(), "2026-11-03T08:45", "2026-11-03T17:30");
    punch(world.staff.id(), "2026-11-04T08:39", "2026-11-04T17:10");
    punch(world.staff.id(), "2026-11-05T08:25");
    WorkflowFixture.Person newcomer =
        fx.newPerson(world.company, world.unit, "Trần Mới Vào", "Nhân viên", null);
    owner.update(
        "update emp_employee set hire_date = date '2026-11-16' where id = ?::uuid", newcomer.id());

    assertThat(timesheet(world.hr, NOVEMBER).statusCode()).isEqualTo(404);
    JsonNode sheet = recompute(NOVEMBER);
    assertThat(sheet.get("status").asString()).isEqualTo("DRAFT");
    assertThat(sheet.get("computedAt").isNull()).isFalse();

    JsonNode staff = row(sheet, world.staff.id());
    assertThat(day(staff, 2).get("symbol").asString()).isEqualTo("X");
    assertThat(day(staff, 2).get("lateMinutes").asInt()).isEqualTo(5);
    assertThat(day(staff, 1).get("symbol").asString()).isEqualTo("NT");
    // AC2: an arrival without a departure is KR, no unit, missing data
    assertThat(day(staff, 5).get("symbol").asString()).isEqualTo("KR");
    assertThat(day(staff, 5).get("missingData").asBoolean()).isTrue();
    assertThat(day(staff, 6).get("symbol").asString()).isEqualTo("V");
    JsonNode totals = staff.get("totals");
    // AC1 (November: 30 days, 9 weekend days) and AC11/AC12 over the month
    assertThat(totals.get("standardUnits").decimalValue()).isEqualByComparingTo("21");
    assertThat(totals.get("workUnits").decimalValue()).isEqualByComparingTo("3");
    assertThat(totals.get("absentUnits").decimalValue()).isEqualByComparingTo("17");
    assertThat(totals.get("missingDays").asInt()).isEqualTo(1);
    assertThat(ints(totals.get("lateCounts"))).containsExactly(2, 1);
    assertThat(totals.get("lateMinutes").asInt()).isEqualTo(29);
    assertThat(totals.get("earlyMinutes").asInt()).isEqualTo(20);

    // AC20: hired on the 16th, the days before are outside employment
    JsonNode late = row(sheet, newcomer.id());
    assertThat(day(late, 10).get("symbol").asString()).isEqualTo("—");
    assertThat(late.get("totals").get("standardUnits").decimalValue()).isEqualByComparingTo("11");
    assertThat(late.get("totals").get("absentUnits").decimalValue()).isEqualByComparingTo("11");

    // AC1: March 2027 has 31 days and 8 weekend days
    JsonNode march = row(recompute("2027-03"), world.staff.id());
    assertThat(march.get("totals").get("standardUnits").decimalValue()).isEqualByComparingTo("23");
  }

  @Test
  void explanationCountsOnlyOnceApproved() throws InterruptedException {
    // AC15: a rejected explanation leaves KR; an approved one gives the full day
    punch(world.staff.id(), "2026-11-05T08:25");
    recompute(NOVEMBER);
    String rejected = explain("2026-11-05");
    HttpResponse<String> no =
        world.managerClient.post(
            "/api/v1/requests/" + rejected + "/reject", "{\"reason\":\"Không hợp lệ\"}");
    assertThat(no.statusCode()).as(no.body()).isEqualTo(200);
    assertThat(day(row(recompute(NOVEMBER), world.staff.id()), 5).get("symbol").asString())
        .isEqualTo("KR");

    String approved = explain("2026-11-05");
    HttpResponse<String> yes =
        world.managerClient.post("/api/v1/requests/" + approved + "/approve", "{}");
    assertThat(yes.statusCode()).as(yes.body()).isEqualTo(200);

    // the draft follows the approval by itself, after commit
    String symbol = "";
    for (int i = 0; i < 50 && !"X".equals(symbol); i++) {
      Thread.sleep(200);
      symbol =
          day(row(read(timesheet(world.hr, NOVEMBER)), world.staff.id()), 5)
              .get("symbol")
              .asString();
    }
    assertThat(symbol).isEqualTo("X");
  }

  @Test
  void handSetDaysNeedReasonAndSurviveRecompute() {
    // AC17
    recompute(NOVEMBER);
    String url =
        "/api/v1/companies/"
            + world.company
            + "/timesheets/"
            + NOVEMBER
            + "/days/"
            + world.staff.id()
            + "/2026-11-06";
    assertThat(world.hr.put(url, "{\"codes\":[\"ANNUAL\",\"WORK\"]}").statusCode()).isEqualTo(400);
    assertThat(world.hr.put(url, "{\"codes\":[\"ANNUAL\"],\"reason\":\"x\"}").statusCode())
        .isEqualTo(422);
    assertThat(world.hr.put(url, "{\"codes\":[\"NOPE\",\"WORK\"],\"reason\":\"x\"}").statusCode())
        .isEqualTo(422);
    assertThat(
            world
                .managerClient
                .put(url, "{\"codes\":[\"ANNUAL\",\"WORK\"],\"reason\":\"x\"}")
                .statusCode())
        .isEqualTo(403);

    HttpResponse<String> set =
        world.hr.put(
            url, "{\"codes\":[\"ANNUAL\",\"WORK\"],\"reason\":\"Nghỉ sáng, quên gửi đơn\"}");
    assertThat(set.statusCode()).as(set.body()).isEqualTo(200);
    JsonNode edited = day(read(set), 6);
    assertThat(edited.get("symbol").asString()).isEqualTo("P/X");
    assertThat(edited.get("workUnits").decimalValue()).isEqualByComparingTo("0.5");
    assertThat(edited.get("manual").get("reason").asString()).isEqualTo("Nghỉ sáng, quên gửi đơn");
    assertThat(edited.get("manual").get("byName").asString()).isNotBlank();

    JsonNode after = day(row(recompute(NOVEMBER), world.staff.id()), 6);
    assertThat(after.get("symbol").asString()).isEqualTo("P/X");
    assertThat(after.get("manual").isNull()).isFalse();
    assertThat(
            owner.queryForObject(
                "select count(*) from audit_log where entity_type = 'TIMESHEET_DAY'"
                    + " and company_id = ?::uuid",
                Long.class,
                world.company))
        .isEqualTo(1L);

    HttpResponse<String> cleared = world.hr.delete(url);
    assertThat(cleared.statusCode()).as(cleared.body()).isEqualTo(200);
    assertThat(day(read(cleared), 6).get("symbol").asString()).isEqualTo("V");
    assertThat(day(read(cleared), 6).get("manual").isNull()).isTrue();
  }

  @Test
  void previewUsesTheRuleSentAndLeavesTheDraft() {
    // AC21
    punch(world.staff.id(), "2026-11-02T08:35", "2026-11-02T17:30");
    punch(world.staff.id(), "2026-11-03T08:45", "2026-11-03T17:30");
    recompute(NOVEMBER);
    Map<String, Object> rule = new LinkedHashMap<>();
    rule.put("lateBuckets", List.of(5));
    rule.put("lateStayFromMinutes", 0);
    rule.put("explainWindowDays", 3);
    rule.put("overtimeRateWeekday", 150);
    rule.put("overtimeRateWeeklyOff", 200);
    rule.put("overtimeRateHoliday", 300);
    rule.put("standardDaysFixed", 26);
    rule.put("symbols", Map.of("WORK", "+"));
    String url = "/api/v1/companies/" + world.company + "/timesheets/" + NOVEMBER + "/preview";
    assertThat(world.managerClient.post(url, fx.write(rule)).statusCode()).isEqualTo(403);

    HttpResponse<String> tried = world.hr.post(url, fx.write(rule));
    assertThat(tried.statusCode()).as(tried.body()).isEqualTo(200);
    JsonNode preview = read(tried);
    assertThat(preview.get("status").asString()).isEqualTo("PREVIEW");
    JsonNode staff = row(preview, world.staff.id());
    assertThat(ints(staff.get("totals").get("lateCounts"))).containsExactly(0, 2);
    assertThat(day(staff, 2).get("symbol").asString()).isEqualTo("+");
    // AC39: a fixed standard replaces the calendar
    assertThat(staff.get("totals").get("standardUnits").decimalValue()).isEqualByComparingTo("26");

    JsonNode draft = row(read(timesheet(world.hr, NOVEMBER)), world.staff.id());
    assertThat(ints(draft.get("totals").get("lateCounts"))).containsExactly(1, 1);
    assertThat(day(draft, 2).get("symbol").asString()).isEqualTo("X");
  }

  @Test
  void rowsFollowTheDataScopeAndTheRight() {
    // AC30
    String warehouse = fx.newUnit(world.company, "Kho Vận", null);
    final WorkflowFixture.Person keeper =
        fx.newPerson(world.company, warehouse, "Phạm Thủ Kho", "Nhân viên", null);
    owner.update(
        "update iam_role_assignment set unit_id = ?::uuid where account_id ="
            + " (select id from iam_account where email = ?)",
        world.unit,
        world.manager.email());
    recompute(NOVEMBER);

    assertThat(timesheet(world.staffClient, NOVEMBER).statusCode()).isEqualTo(403);
    assertThat(
            world
                .managerClient
                .post(
                    "/api/v1/companies/" + world.company + "/timesheets/" + NOVEMBER + "/recompute",
                    "{}")
                .statusCode())
        .isEqualTo(403);
    ApiClient manager = fx.login(world.manager.email());
    List<String> seen = employees(read(timesheet(manager, NOVEMBER)));
    assertThat(seen).contains(world.staff.id(), world.manager.id()).doesNotContain(keeper.id());
    assertThat(employees(read(timesheet(world.hr, NOVEMBER)))).contains(keeper.id());
  }

  @Test
  void reducedHoursComeOffLatenessForWomenOnly() {
    // AC29 through the timesheet; Q16 rules on entries
    owner.update("update emp_employee set gender = 'FEMALE' where id = ?::uuid", world.staff.id());
    punch(world.staff.id(), "2026-11-03T08:45", "2026-11-03T17:30");
    String url = "/api/v1/companies/" + world.company + "/reduced-hours";
    assertThat(
            world.hr.post(url, reduced(world.manager.id(), "NURSING", "01", "30", 60)).statusCode())
        .isEqualTo(422);
    assertThat(
            world
                .hr
                .post(url, reduced(world.staff.id(), "MENSTRUATION", "10", "13", 30))
                .statusCode())
        .isEqualTo(422);
    HttpResponse<String> nursing =
        world.hr.post(url, reduced(world.staff.id(), "NURSING", "01", "30", 60));
    assertThat(nursing.statusCode()).as(nursing.body()).isEqualTo(201);
    assertThat(
            world.hr.post(url, reduced(world.staff.id(), "NURSING", "20", "25", 60)).statusCode())
        .isEqualTo(422);
    assertThat(read(world.hr.get(url))).hasSize(1);

    JsonNode staff = row(recompute(NOVEMBER), world.staff.id());
    assertThat(day(staff, 3).get("lateMinutes").asInt()).isZero();
    assertThat(day(staff, 3).get("symbol").asString()).isEqualTo("X");

    String id = read(nursing).get("id").asString();
    assertThat(world.hr.delete("/api/v1/reduced-hours/" + id).statusCode()).isEqualTo(204);
    assertThat(day(row(recompute(NOVEMBER), world.staff.id()), 3).get("lateMinutes").asInt())
        .isEqualTo(15);
  }

  // --------------------------------------------------------------------------- helpers

  /** Weekends off and a single 08:30–17:30 shift (90 minutes lunch) for the unit. */
  private void officeHours() {
    HttpResponse<String> schedule =
        world.hr.put(
            "/api/v1/companies/" + world.company + "/work-schedule",
            fx.write(Map.of("weeklyDaysOff", List.of(6, 7))));
    assertThat(schedule.statusCode()).as(schedule.body()).isEqualTo(200);
    Map<String, Object> shift = new LinkedHashMap<>();
    shift.put("name", "Hành chính");
    shift.put("startTime", "08:30");
    shift.put("endTime", "17:30");
    shift.put("breakMinutes", 90);
    shift.put("lateGraceMinutes", 0);
    shift.put("earlyLeaveGraceMinutes", 0);
    HttpResponse<String> created =
        world.hr.post("/api/v1/companies/" + world.company + "/shifts", fx.write(shift));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    HttpResponse<String> assigned =
        world.hr.post(
            "/api/v1/companies/" + world.company + "/shift-assignments",
            fx.write(
                Map.of(
                    "shiftId",
                    read(created).get("id").asString(),
                    "targetType",
                    "UNIT",
                    "unitId",
                    world.unit,
                    "fromDate",
                    "2026-01-01")));
    assertThat(assigned.statusCode()).as(assigned.body()).isEqualTo(201);
  }

  /** Punches at Vietnam wall-clock times, stored on their own day (test data). */
  private void punch(String employeeId, String... times) {
    for (String time : times) {
      LocalDateTime at = LocalDateTime.parse(time);
      owner.update(
          "insert into att_punch (id, group_id, company_id, employee_id, punched_at, work_date,"
              + " source, created_at) values (?, ?, ?::uuid, ?::uuid, ?, ?, 'FILE', ?)",
          UUID.randomUUID(),
          organization.groupId(),
          world.company,
          employeeId,
          Timestamp.from(at.atZone(VN).toInstant()),
          Date.valueOf(at.toLocalDate()),
          Timestamp.from(Instant.now()));
    }
  }

  private String explain(String date) {
    String typeId = fx.typeId(world.hr, world.company, "Giải trình chấm công");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(typeId, "Ngày"), date);
    values.put(world.fieldId(typeId, "Nội dung giải trình"), "Quên chấm giờ ra");
    HttpResponse<String> sent = world.submit(world.staffClient, world.body(typeId, values));
    assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
    return read(sent).get("id").asString();
  }

  private String reduced(String employeeId, String kind, String fromDay, String toDay, int min) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("employeeId", employeeId);
    body.put("kind", kind);
    body.put("fromDate", "2026-11-" + fromDay);
    body.put("toDate", "2026-11-" + toDay);
    body.put("minutes", min);
    return fx.write(body);
  }

  private JsonNode recompute(String month) {
    HttpResponse<String> response =
        world.hr.post(
            "/api/v1/companies/" + world.company + "/timesheets/" + month + "/recompute", "{}");
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return read(response);
  }

  private HttpResponse<String> timesheet(ApiClient client, String month) {
    return client.get("/api/v1/companies/" + world.company + "/timesheets/" + month);
  }

  private static JsonNode row(JsonNode sheet, String employeeId) {
    for (JsonNode row : sheet.get("rows")) {
      if (row.get("employeeId").asString().equals(employeeId)) {
        return row;
      }
    }
    throw new AssertionError("no row for " + employeeId);
  }

  private static JsonNode day(JsonNode row, int dayOfMonth) {
    for (JsonNode day : row.get("days")) {
      if (LocalDate.parse(day.get("date").asString()).getDayOfMonth() == dayOfMonth) {
        return day;
      }
    }
    throw new AssertionError("no day " + dayOfMonth);
  }

  private static List<Integer> ints(JsonNode array) {
    List<Integer> values = new ArrayList<>();
    array.forEach(v -> values.add(v.asInt()));
    return values;
  }

  private static List<String> employees(JsonNode sheet) {
    List<String> ids = new ArrayList<>();
    sheet.get("rows").forEach(r -> ids.add(r.get("employeeId").asString()));
    return ids;
  }

  private JsonNode read(HttpResponse<String> response) {
    return fx.read(response);
  }
}
