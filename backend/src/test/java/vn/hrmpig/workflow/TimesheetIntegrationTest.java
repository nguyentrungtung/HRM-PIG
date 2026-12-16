package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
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
 * TASK-036 slices 4–5: the monthly draft from punches, shifts and approved requests (AC1, AC2,
 * AC11, AC15, AC20), hand-set days (AC17), "Tính thử" (AC21), data scope (AC30), reduced hours
 * (AC29), closing, reopening and versions (AC3, AC4, AC32, AC34), "Áp dụng phép" (AC18), overtime
 * and holidays (AC31, AC37, AC38, AC40), unpaid months (AC33) and unit changes (AC41). Lives next
 * to the workflow fixtures because requests feed the timesheet.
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
  @MockitoBean private Clock clock;

  private WorkflowFixture fx;
  private RequestWorld world;
  private JdbcTemplate owner;

  @BeforeEach
  void world() {
    stubDefaultClock();
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx = new WorkflowFixture(port, json, accounts, passwordEncoder, organization.groupId(), owner);
    world = new RequestWorld(fx, owner, organization.groupId());
    officeHours();
  }

  private void stubDefaultClock() {
    doAnswer(inv -> Instant.now()).when(clock).instant();
    doReturn(ZoneOffset.UTC).when(clock).getZone();
    doAnswer(inv -> Clock.fixed(clock.instant(), inv.getArgument(0))).when(clock).withZone(any());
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
    // Sunday 08/11 has no session: one code only
    assertThat(
            world
                .hr
                .put(
                    url.replace("2026-11-06", "2026-11-08"),
                    "{\"codes\":[\"ANNUAL\",\"WORK\"],\"reason\":\"x\"}")
                .statusCode())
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

    // one code for the whole day applies to both sessions
    HttpResponse<String> whole =
        world.hr.put(url, "{\"codes\":[\"ANNUAL\"],\"reason\":\"Nghỉ cả ngày\"}");
    assertThat(whole.statusCode()).as(whole.body()).isEqualTo(200);
    assertThat(day(read(whole), 6).get("symbol").asString()).isEqualTo("P");
    assertThat(strings(day(read(whole), 6).get("manual").get("codes")))
        .containsExactly("ANNUAL", "ANNUAL");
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

  @Test
  void closingNeedsNoWaitingRequestsAndKeepsVersions() {
    // AC34, AC4, AC3, AC32
    punch(world.staff.id(), "2026-11-02T08:30", "2026-11-02T17:30");
    recompute(NOVEMBER);
    String waiting = explain("2026-11-05");

    HttpResponse<String> refused = close(NOVEMBER, "{}");
    assertThat(refused.statusCode()).as(refused.body()).isEqualTo(409);
    JsonNode listed = read(refused).get("pendingRequests");
    assertThat(listed).hasSize(1);
    assertThat(listed.get(0).get("requestId").asString()).isEqualTo(waiting);
    assertThat(close(NOVEMBER, "{\"force\":true}").statusCode()).isEqualTo(400);
    assertThat(world.managerClient.post(monthUrl(NOVEMBER) + "/close", "{}").statusCode())
        .isEqualTo(403);

    HttpResponse<String> closed =
        close(NOVEMBER, "{\"force\":true,\"reason\":\"Đơn giải trình xử lý tháng sau\"}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
    assertThat(read(closed).get("status").asString()).isEqualTo("CLOSED");
    assertThat(read(closed).get("versions").asInt()).isEqualTo(1);
    assertThat(read(closed).get("closedByName").asString()).isNotBlank();
    assertThat(close(NOVEMBER, "{}").statusCode()).isEqualTo(409);

    // AC4: the closed month is read only
    assertThat(world.hr.post(monthUrl(NOVEMBER) + "/recompute", "{}").statusCode()).isEqualTo(409);
    assertThat(
            world
                .hr
                .put(
                    monthUrl(NOVEMBER) + "/days/" + world.staff.id() + "/2026-11-06",
                    "{\"codes\":[\"ANNUAL\",\"WORK\"],\"reason\":\"x\"}")
                .statusCode())
        .isEqualTo(409);
    String typeId = fx.typeId(world.hr, world.company, "Giải trình chấm công");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(typeId, "Ngày"), "2026-11-06");
    values.put(world.fieldId(typeId, "Nội dung giải trình"), "Quên chấm");
    HttpResponse<String> late = world.submit(world.staffClient, world.body(typeId, values));
    assertThat(late.statusCode()).as(late.body()).isBetween(400, 499);
    assertThat(importNovember()).isEqualTo(0);

    // AC3: no reason, no reopen
    assertThat(world.hr.post(monthUrl(NOVEMBER) + "/reopen", "{}").statusCode()).isEqualTo(400);
    assertThat(world.hr.post(monthUrl(NOVEMBER) + "/reopen", "{\"reason\":\" \"}").statusCode())
        .isEqualTo(400);
    HttpResponse<String> reopened =
        world.hr.post(monthUrl(NOVEMBER) + "/reopen", "{\"reason\":\"Sai giờ ra ngày 02\"}");
    assertThat(reopened.statusCode()).as(reopened.body()).isEqualTo(200);
    assertThat(read(reopened).get("status").asString()).isEqualTo("DRAFT");
    assertThat(world.hr.post(monthUrl(NOVEMBER) + "/reopen", "{\"reason\":\"x\"}").statusCode())
        .isEqualTo(409);
    recompute(NOVEMBER);
    assertThat(close(NOVEMBER, "{\"force\":true,\"reason\":\"Vẫn còn đơn\"}").statusCode())
        .isEqualTo(200);

    // AC32: two versions, the first one says who reopened it and why
    HttpResponse<String> listedVersions = world.hr.get(monthUrl(NOVEMBER) + "/versions");
    assertThat(listedVersions.statusCode()).as(listedVersions.body()).isEqualTo(200);
    JsonNode versions = read(listedVersions);
    assertThat(versions).hasSize(2);
    assertThat(versions.get(0).get("number").asInt()).isEqualTo(2);
    assertThat(versions.get(0).get("reopenedAt").isNull()).isTrue();
    assertThat(versions.get(1).get("reopenReason").asString()).isEqualTo("Sai giờ ra ngày 02");
    assertThat(versions.get(1).get("reopenedByName").asString()).isNotBlank();
    assertThat(versions.get(1).get("closeReason").asString())
        .isEqualTo("Đơn giải trình xử lý tháng sau");
    HttpResponse<String> first = world.hr.get(monthUrl(NOVEMBER) + "/versions/1");
    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    JsonNode sheet = read(first).get("sheet");
    assertThat(sheet.get("status").asString()).isEqualTo("CLOSED");
    assertThat(day(row(sheet, world.staff.id()), 2).get("symbol").asString()).isEqualTo("X");
    assertThat(world.hr.get(monthUrl(NOVEMBER) + "/versions/3").statusCode()).isEqualTo(404);
    assertThat(world.staffClient.get(monthUrl(NOVEMBER) + "/versions").statusCode()).isEqualTo(403);
    assertThat(
            owner.queryForObject(
                "select count(*) from audit_log where entity_type = 'TIMESHEET'"
                    + " and company_id = ?::uuid",
                Long.class,
                world.company))
        .isEqualTo(3L);
  }

  @Test
  void applyLeaveTakesTheBalanceAtCloseAndGivesItBackOnReopen() {
    // AC18
    world.setBalance(world.staff.id(), 2026, "12", "100");
    recompute(NOVEMBER);
    String url = monthUrl(NOVEMBER) + "/days/" + world.staff.id();
    HttpResponse<String> poor = world.hr.put(url + "/2026-11-06/apply-leave", "{\"apply\":true}");
    assertThat(poor.statusCode()).as(poor.body()).isEqualTo(422);
    assertThat(read(poor).get("code").asString()).isEqualTo("ATT_LEAVE_NOT_ENOUGH");

    owner.update(
        "update lv_balance set used = 0 where employee_id = ?::uuid and year = 2026",
        world.staff.id());
    assertThat(world.hr.put(url + "/2026-11-01/apply-leave", "{\"apply\":true}").statusCode())
        .isEqualTo(422);
    HttpResponse<String> ticked = world.hr.put(url + "/2026-11-06/apply-leave", "{\"apply\":true}");
    assertThat(ticked.statusCode()).as(ticked.body()).isEqualTo(200);
    assertThat(day(read(ticked), 6).get("symbol").asString()).isEqualTo("P");
    assertThat(day(read(ticked), 6).get("applyLeave").asBoolean()).isTrue();
    // ticking stays through a recompute
    assertThat(day(row(recompute(NOVEMBER), world.staff.id()), 6).get("symbol").asString())
        .isEqualTo("P");

    double before = world.used(world.staff.id(), 2026);
    HttpResponse<String> closed = close(NOVEMBER, "{}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(before + 1);
    JsonNode day = day(row(read(closed), world.staff.id()), 6);
    assertThat(day.get("symbol").asString()).isEqualTo("P");
    assertThat(day.get("leaveApplied").decimalValue()).isEqualByComparingTo("1");

    assertThat(world.hr.post(monthUrl(NOVEMBER) + "/reopen", "{\"reason\":\"Sửa\"}").statusCode())
        .isEqualTo(200);
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(before);
    HttpResponse<String> unticked =
        world.hr.put(url + "/2026-11-06/apply-leave", "{\"apply\":false}");
    assertThat(unticked.statusCode()).as(unticked.body()).isEqualTo(200);
    assertThat(day(read(unticked), 6).get("symbol").asString()).isEqualTo("V");
    assertThat(day(read(unticked), 6).get("leaveApplied").decimalValue()).isZero();
  }

  @Test
  void overtimeNeedsRequestAndHolidaysArePaid() {
    // AC37: approved 3 hours, stayed until 19:00 after a 17:30 shift end → 1.5 hours
    punch(world.staff.id(), "2026-11-02T08:30", "2026-11-02T19:00");
    punch(world.staff.id(), "2026-11-03T08:30", "2026-11-03T19:00");
    // AC38: punches on a Sunday holiday without a request
    punch(world.staff.id(), "2026-11-08T08:30", "2026-11-08T12:00");
    String typeId = fx.typeId(world.hr, world.company, "Làm thêm giờ");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(typeId, "Ngày"), "2026-11-02");
    values.put(world.fieldId(typeId, "Số giờ"), 3);
    values.put(world.fieldId(typeId, "Nội dung công việc"), "Chốt số liệu");
    HttpResponse<String> sent = world.submit(world.staffClient, world.body(typeId, values));
    assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
    HttpResponse<String> yes =
        world.managerClient.post(
            "/api/v1/requests/" + read(sent).get("id").asString() + "/approve", "{}");
    assertThat(yes.statusCode()).as(yes.body()).isEqualTo(200);
    // AC31: a holiday on Sunday 08/11 and its compensatory day on Monday 09/11
    holiday("2026-11-08", "Lễ", "HOLIDAY");
    holiday("2026-11-09", "Nghỉ bù lễ", "COMPENSATORY");

    JsonNode staff = row(recompute(NOVEMBER), world.staff.id());
    assertThat(day(staff, 2).get("overtimeHours").decimalValue()).isEqualByComparingTo("1.5");
    assertThat(day(staff, 3).get("overtimeHours").decimalValue()).isZero();
    assertThat(day(staff, 3).get("lateStayMinutes").asInt()).isEqualTo(90);
    assertThat(day(staff, 8).get("symbol").asString()).isEqualTo("L");
    assertThat(strings(day(staff, 8).get("flags"))).contains("PUNCH_ON_DAY_OFF");
    assertThat(day(staff, 9).get("symbol").asString()).isEqualTo("L");
    JsonNode totals = staff.get("totals");
    assertThat(totals.get("overtimeHours").decimalValue()).isEqualByComparingTo("1.5");
    // AC40: worked 2 days + 1 holiday are paid, the compensatory day is not an absence
    assertThat(totals.get("holidayUnits").decimalValue()).isEqualByComparingTo("1");
    assertThat(totals.get("paidUnits").decimalValue()).isEqualByComparingTo("3");
    // 21 weekdays less 2 worked and the compensatory day
    assertThat(totals.get("absentUnits").decimalValue()).isEqualByComparingTo("18");
  }

  @Test
  void fourteenUnpaidDaysStopInsuranceAndLeaveAccrual() {
    // AC33
    recompute(NOVEMBER);
    String url = monthUrl(NOVEMBER) + "/days/" + world.staff.id() + "/2026-11-";
    int[] days = {2, 3, 4, 5, 6, 9, 10, 11, 12, 13, 16, 17, 18, 19};
    for (int d : days) {
      HttpResponse<String> set =
          world.hr.put(
              url + String.format("%02d", d),
              "{\"codes\":[\"UNPAID\",\"UNPAID\"],\"reason\":\"Nghỉ không lương\"}");
      assertThat(set.statusCode()).as(set.body()).isEqualTo(200);
    }
    JsonNode staff = row(read(timesheet(world.hr, NOVEMBER)), world.staff.id());
    assertThat(staff.get("totals").get("unpaidUnits").decimalValue()).isEqualByComparingTo("14");
    assertThat(staff.get("totals").get("noSocialInsurance").asBoolean()).isTrue();
    assertThat(
            row(read(timesheet(world.hr, NOVEMBER)), world.manager.id())
                .get("totals")
                .get("noSocialInsurance")
                .asBoolean())
        .isFalse();

    BigDecimal before = entitled(world.staff.id());
    assertThat(close(NOVEMBER, "{}").statusCode()).isEqualTo(200);
    assertThat(entitled(world.staff.id())).isLessThan(before);
  }

  @Test
  void unitChangeMidMonthUsesEachUnitsShift() {
    // AC41: 08:30 shift until the 15th, 07:30 shift from the 16th
    String early = fx.newUnit(world.company, "Xưởng", null);
    assignShift(early, "Ca sớm", "07:30", "16:30");
    owner.update(
        "delete from emp_assignment where employee_id = ?::uuid and kind = 'PRIMARY'",
        world.staff.id());
    primary(world.staff.id(), world.unit, "2026-01-01", "2026-11-15");
    primary(world.staff.id(), early, "2026-11-16", null);
    punch(world.staff.id(), "2026-11-10T08:30", "2026-11-10T17:30");
    punch(world.staff.id(), "2026-11-17T08:00", "2026-11-17T16:30");

    JsonNode staff = row(recompute(NOVEMBER), world.staff.id());
    assertThat(day(staff, 10).get("lateMinutes").asInt()).isZero();
    assertThat(day(staff, 17).get("lateMinutes").asInt()).isEqualTo(30);
  }

  @Test
  void concurrentFirstRecomputesCreateOneTimesheet() throws Exception {
    ApiClient hr2 = fx.userWithRole(world.company, "HR");
    String october = "2026-10";
    String url = monthUrl(october) + "/recompute";
    CyclicBarrier barrier = new CyclicBarrier(2);
    CompletableFuture<HttpResponse<String>> first =
        CompletableFuture.supplyAsync(() -> {
          try {
            barrier.await(5, TimeUnit.SECONDS);
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
          return world.hr.post(url, "{}");
        });
    CompletableFuture<HttpResponse<String>> second =
        CompletableFuture.supplyAsync(() -> {
          try {
            barrier.await(5, TimeUnit.SECONDS);
          } catch (Exception e) {
            throw new RuntimeException(e);
          }
          return hr2.post(url, "{}");
        });

    HttpResponse<String> r1 = first.get(15, TimeUnit.SECONDS);
    HttpResponse<String> r2 = second.get(15, TimeUnit.SECONDS);
    assertThat(r1.statusCode()).as(r1.body()).isEqualTo(200);
    assertThat(r2.statusCode()).as(r2.body()).isEqualTo(200);
    assertThat(
            owner.queryForObject(
                "select count(*) from att_timesheet where company_id = ?::uuid"
                    + " and month = date '2026-10-01'",
                Integer.class,
                world.company))
        .isEqualTo(1);
  }

  @Test
  void closedTimesheetKeepsRowsAfterEmploymentDatesChange() throws IOException {
    WorkflowFixture.Person movedHire =
        fx.newPerson(world.company, world.unit, "Trần Đổi Ngày Vào", "Nhân viên", null);
    WorkflowFixture.Person decNewcomer =
        fx.newPerson(world.company, world.unit, "Lê Vào Tháng 12", "Nhân viên", null);
    owner.update(
        "update emp_employee set hire_date = date '2026-12-05' where id = ?::uuid",
        decNewcomer.id());
    punch(world.staff.id(), "2026-11-02T08:30", "2026-11-02T17:30");

    JsonNode beforeClose = recompute(NOVEMBER);
    assertThat(employees(beforeClose))
        .contains(world.staff.id(), movedHire.id())
        .doesNotContain(decNewcomer.id());
    HttpResponse<String> closed = close(NOVEMBER, "{}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);

    owner.update(
        "update emp_employee set leaving_on = date '2026-10-15', status = 'TERMINATED'"
            + " where id = ?::uuid",
        world.staff.id());
    owner.update(
        "update emp_employee set hire_date = date '2026-12-10' where id = ?::uuid", movedHire.id());

    HttpResponse<String> viewed = timesheet(world.hr, NOVEMBER);
    assertThat(viewed.statusCode()).as(viewed.body()).isEqualTo(200);
    assertThat(employees(read(viewed)))
        .contains(world.staff.id(), movedHire.id())
        .doesNotContain(decNewcomer.id());

    HttpResponse<byte[]> exported = world.hr.getBytes(monthUrl(NOVEMBER) + "/export");
    assertThat(exported.statusCode()).isEqualTo(200);
    List<String> exportedCodes = new ArrayList<>();
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(exported.body()))) {
      DataFormatter fmt = new DataFormatter();
      for (Row r : wb.getSheetAt(0)) {
        String cell = fmt.formatCellValue(r.getCell(1));
        if (!cell.isBlank()) {
          exportedCodes.add(cell.strip());
        }
      }
    }
    assertThat(exportedCodes)
        .contains(employeeCode(world.staff.id()), employeeCode(movedHire.id()))
        .doesNotContain(employeeCode(decNewcomer.id()));

    HttpResponse<String> v1 = world.hr.get(monthUrl(NOVEMBER) + "/versions/1");
    assertThat(v1.statusCode()).as(v1.body()).isEqualTo(200);
    assertThat(employees(read(v1).get("sheet")))
        .contains(world.staff.id(), movedHire.id())
        .doesNotContain(decNewcomer.id());

    HttpResponse<String> mine =
        world.staffClient.get("/api/v1/attendance/my-timesheets/" + NOVEMBER);
    assertThat(mine.statusCode()).as(mine.body()).isEqualTo(200);
    assertThat(employees(read(mine))).containsExactly(world.staff.id());
  }

  private String employeeCode(String employeeId) {
    return owner.queryForObject(
        "select code from emp_employee where id = ?::uuid", String.class, employeeId);
  }

  @Test
  void recomputeStampsTheInjectedClock() {
    Instant fixed1 = Instant.parse("2026-11-20T03:45:00Z");
    Instant fixed2 = Instant.parse("2026-11-21T04:15:00Z");
    try {
      doReturn(fixed1).when(clock).instant();
      JsonNode sheet = recompute(NOVEMBER);
      assertThat(Instant.parse(sheet.get("computedAt").asString())).isEqualTo(fixed1);

      String dayUrl = monthUrl(NOVEMBER) + "/days/" + world.staff.id() + "/2026-11-06";
      HttpResponse<String> edited =
          world.hr.put(dayUrl, "{\"codes\":[\"ANNUAL\"],\"reason\":\"Nghỉ phép\"}");
      assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
      JsonNode manual = day(read(edited), 6).get("manual");
      assertThat(Instant.parse(manual.get("at").asString())).isEqualTo(fixed1);

      String typeId = fx.typeId(world.hr, world.company, "Giải trình chấm công");
      Map<String, Object> values = new LinkedHashMap<>();
      values.put(world.fieldId(typeId, "Ngày"), "2026-11-05");
      values.put(world.fieldId(typeId, "Nội dung giải trình"), "Quên chấm");
      HttpResponse<String> submitted = world.submit(world.staffClient, world.body(typeId, values));
      assertThat(submitted.statusCode()).as(submitted.body()).isEqualTo(201);
      JsonNode submittedBody = read(submitted);
      assertThat(Instant.parse(submittedBody.get("submittedAt").asString())).isEqualTo(fixed1);
      String reqId = submittedBody.get("id").asString();

      HttpResponse<String> approved =
          world.managerClient.post("/api/v1/requests/" + reqId + "/approve", "{}");
      assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
      JsonNode approvedBody = read(approved);
      assertThat(Instant.parse(approvedBody.get("decidedAt").asString())).isEqualTo(fixed1);
      assertThat(Instant.parse(approvedBody.get("steps").get(0).get("decidedAt").asString()))
          .isEqualTo(fixed1);

      doReturn(fixed2).when(clock).instant();
      HttpResponse<String> revoked =
          world.hr.post("/api/v1/requests/" + reqId + "/revoke", "{\"reason\":\"Thu hồi\"}");
      assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(200);
      assertThat(Instant.parse(read(revoked).get("decidedAt").asString())).isEqualTo(fixed2);

      HttpResponse<String> closed = close(NOVEMBER, "{}");
      assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
      assertThat(Instant.parse(read(closed).get("closedAt").asString())).isEqualTo(fixed2);
    } finally {
      stubDefaultClock();
    }
  }

  // --------------------------------------------------------------------------- helpers

  /** Weekends off and a single 08:30–17:30 shift (90 minutes lunch) for the unit. */
  @Test
  void employeesSeeTheirOwnLineAndTheExportCarriesTheLegend() throws IOException {
    // AC19
    punch(world.staff.id(), "2026-11-02T08:30", "2026-11-02T17:30");
    String mine = "/api/v1/attendance/my-timesheets/" + NOVEMBER;
    assertThat(world.staffClient.get(mine).statusCode()).isEqualTo(404);
    recompute(NOVEMBER);
    JsonNode draft = read(world.staffClient.get(mine));
    assertThat(draft.get("status").asString()).isEqualTo("DRAFT");
    assertThat(employees(draft)).containsExactly(world.staff.id());
    assertThat(symbols(draft)).contains("X", "V", "KR", "P", "L");
    HttpResponse<String> closed = close(NOVEMBER, "{}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
    JsonNode own = read(world.staffClient.get(mine));
    assertThat(own.get("status").asString()).isEqualTo("CLOSED");
    assertThat(employees(own)).containsExactly(world.staff.id());
    assertThat(world.staffClient.get("/api/v1/attendance/my-timesheets/2026-13").statusCode())
        .isEqualTo(400);

    // AC22: day symbols, totals, legend under the table; the right of TIMESHEETS:VIEW is needed
    assertThat(world.staffClient.getBytes(monthUrl(NOVEMBER) + "/export").statusCode())
        .isEqualTo(403);
    HttpResponse<byte[]> file = world.hr.getBytes(monthUrl(NOVEMBER) + "/export");
    assertThat(file.statusCode()).isEqualTo(200);
    assertThat(file.headers().firstValue("Content-Disposition").orElse(""))
        .contains("bang-cong-2026-11.xlsx");
    String code = row(own, world.staff.id()).get("employeeCode").asString();
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.body()))) {
      Sheet sheet = wb.getSheetAt(0);
      DataFormatter text = new DataFormatter();
      assertThat(text.formatCellValue(sheet.getRow(0).getCell(0))).contains("11/2026", "Đã chốt");
      Row header = sheet.getRow(2);
      assertThat(text.formatCellValue(header.getCell(4))).isEqualTo("1");
      assertThat(text.formatCellValue(header.getCell(4 + 30))).isEqualTo("Công chuẩn");
      Row staff = null;
      int legendAt = -1;
      for (Row r : sheet) {
        String second = text.formatCellValue(r.getCell(1));
        if (code.equals(second)) {
          staff = r;
        }
        if ("Ký hiệu".equals(second)) {
          legendAt = r.getRowNum();
        }
      }
      assertThat(staff).isNotNull();
      assertThat(text.formatCellValue(staff.getCell(4 + 1))).isEqualTo("X");
      assertThat(text.formatCellValue(staff.getCell(4))).isEqualTo("NT");
      assertThat(text.formatCellValue(staff.getCell(4 + 30))).isEqualTo("21");
      assertThat(legendAt).isGreaterThan(staff.getRowNum());
      assertThat(text.formatCellValue(sheet.getRow(legendAt + 1).getCell(1))).isEqualTo("X");
      assertThat(text.formatCellValue(sheet.getRow(legendAt + 1).getCell(2))).isEqualTo("Đi làm");
    }
    assertThat(
            owner.queryForObject(
                "select count(*) from audit_log where entity_type = 'TIMESHEET'"
                    + " and action = 'VIEW_SENSITIVE' and company_id = ?::uuid",
                Integer.class,
                world.company))
        .isEqualTo(1);
  }

  private static List<String> symbols(JsonNode sheet) {
    List<String> values = new ArrayList<>();
    sheet.get("legend").forEach(item -> values.add(item.get("symbol").asString()));
    return values;
  }

  @Test
  void revokingApprovedLeaveRecomputesDraftButNotClosedMonth() throws InterruptedException {
    // AC36
    world.setBalance(world.staff.id(), 2026, "12", "0");
    String first = approvedLeave("2026-11-09/2026-11-09");
    recompute(NOVEMBER);
    assertThat(symbolOn(9)).isEqualTo("P");

    HttpResponse<String> revoked =
        world.hr.post(
            "/api/v1/requests/" + first + "/revoke", "{\"reason\":\"Nhân viên vẫn đi làm\"}");
    assertThat(revoked.statusCode()).as(revoked.body()).isEqualTo(200);
    String symbol = symbolOn(9);
    for (int i = 0; i < 50 && !"V".equals(symbol); i++) {
      Thread.sleep(200);
      symbol = symbolOn(9);
    }
    assertThat(symbol).isEqualTo("V");

    final String second = approvedLeave("2026-11-10/2026-11-10");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(world.annualId, RequestWorld.PERIOD), "2026-11-12/2026-11-12");
    values.put(world.fieldId(world.annualId, RequestWorld.DAYS), "1");
    HttpResponse<String> sent = world.submit(world.staffClient, world.body(world.annualId, values));
    assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
    String waiting = read(sent).get("id").asString();
    HttpResponse<String> closed =
        close(NOVEMBER, "{\"force\":true,\"reason\":\"Đơn ngày 12 duyệt sau\"}");
    assertThat(closed.statusCode()).as(closed.body()).isEqualTo(200);
    HttpResponse<String> locked =
        world.hr.post("/api/v1/requests/" + second + "/revoke", "{\"reason\":\"Muộn\"}");
    assertThat(locked.statusCode()).isEqualTo(422);
    assertThat(read(locked).get("code").asString()).isEqualTo("WORKFLOW_PERIOD_LOCKED");

    // the final approval of a request in a closed month waits until HR reopens it
    double usedBefore = world.used(world.staff.id(), 2026);
    HttpResponse<String> lateApproval =
        world.managerClient.post("/api/v1/requests/" + waiting + "/approve", "{}");
    assertThat(lateApproval.statusCode()).as(lateApproval.body()).isEqualTo(422);
    assertThat(read(lateApproval).get("code").asString()).isEqualTo("WORKFLOW_PERIOD_LOCKED");
    assertThat(world.used(world.staff.id(), 2026)).isEqualTo(usedBefore);
  }

  /** A one-day annual leave of the staff member, approved by the manager; returns its id. */
  private String approvedLeave(String period) {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(world.fieldId(world.annualId, RequestWorld.PERIOD), period);
    values.put(world.fieldId(world.annualId, RequestWorld.DAYS), "1");
    HttpResponse<String> sent = world.submit(world.staffClient, world.body(world.annualId, values));
    assertThat(sent.statusCode()).as(sent.body()).isEqualTo(201);
    String id = read(sent).get("id").asString();
    HttpResponse<String> approved =
        world.managerClient.post("/api/v1/requests/" + id + "/approve", "{}");
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);
    return id;
  }

  private String symbolOn(int dayOfMonth) {
    return day(row(read(timesheet(world.hr, NOVEMBER)), world.staff.id()), dayOfMonth)
        .get("symbol")
        .asString();
  }

  private void officeHours() {
    HttpResponse<String> schedule =
        world.hr.put(
            "/api/v1/companies/" + world.company + "/work-schedule",
            fx.write(Map.of("weeklyDaysOff", List.of(6, 7))));
    assertThat(schedule.statusCode()).as(schedule.body()).isEqualTo(200);
    assignShift(world.unit, "Hành chính", "08:30", "17:30");
  }

  /** A shift with 90 minutes lunch and no grace, worked by {@code unitId} from 2026. */
  private void assignShift(String unitId, String name, String start, String end) {
    Map<String, Object> shift = new LinkedHashMap<>();
    shift.put("name", name);
    shift.put("startTime", start);
    shift.put("endTime", end);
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
                    unitId,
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

  /** A main post of the employee in the unit (test data). */
  private void primary(String employeeId, String unitId, String from, String to) {
    owner.update(
        "insert into emp_assignment (id, group_id, company_id, employee_id, kind, unit_id,"
            + " job_title, start_date, end_date, created_at, updated_at) values (?, ?,"
            + " ?::uuid, ?::uuid, 'PRIMARY', ?::uuid, 'Nhân viên', ?::date, ?::date, now(),"
            + " now())",
        UUID.randomUUID(),
        organization.groupId(),
        world.company,
        employeeId,
        unitId,
        from,
        to);
  }

  private void holiday(String date, String name, String kind) {
    HttpResponse<String> created =
        world.hr.post(
            "/api/v1/companies/" + world.company + "/holidays",
            fx.write(Map.of("holidayDate", date, "name", name, "kind", kind)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
  }

  private BigDecimal entitled(String employeeId) {
    HttpResponse<String> listed =
        world.hr.get("/api/v1/companies/" + world.company + "/leave-balances?year=2026&size=100");
    assertThat(listed.statusCode()).as(listed.body()).isEqualTo(200);
    for (JsonNode b : read(listed).get("content")) {
      if (b.get("employeeId").asString().equals(employeeId)) {
        return b.get("entitled").decimalValue();
      }
    }
    throw new AssertionError("no balance for " + employeeId);
  }

  /** Imports one punch of the staff member on 2026-11-09 from a CSV; returns the rows inserted. */
  private int importNovember() {
    String code =
        owner.queryForObject(
            "select code from emp_employee where id = ?::uuid", String.class, world.staff.id());
    HttpResponse<String> mapping =
        world.hr.post(
            "/api/v1/companies/" + world.company + "/attendance-import-mappings",
            fx.write(
                Map.of(
                    "name", "CSV",
                    "attendanceCodeColumn", "MaCC",
                    "timeMode", "SPLIT",
                    "dateColumn", "Ngay",
                    "timeColumn", "Gio",
                    "dateFormat", "dd/MM/yyyy",
                    "timeFormat", "HH:mm",
                    "headerRow", 1)));
    assertThat(mapping.statusCode()).as(mapping.body()).isEqualTo(201);
    HttpResponse<String> imported =
        world.hr.postMultipart(
            "/api/v1/companies/"
                + world.company
                + "/attendance-imports?mappingId="
                + read(mapping).get("id").asString(),
            "file",
            "punches.csv",
            "text/csv",
            ("MaCC,Ngay,Gio\n" + code + ",09/11/2026,08:00\n").getBytes(StandardCharsets.UTF_8));
    assertThat(imported.statusCode()).as(imported.body()).isEqualTo(200);
    JsonNode result = read(imported);
    assertThat(result.get("errors").get(0).get("reason").asString()).contains("đã chốt");
    return result.get("insertedCount").asInt();
  }

  private HttpResponse<String> close(String month, String body) {
    return world.hr.post(monthUrl(month) + "/close", body);
  }

  private String monthUrl(String month) {
    return "/api/v1/companies/" + world.company + "/timesheets/" + month;
  }

  private static List<String> strings(JsonNode array) {
    List<String> values = new ArrayList<>();
    array.forEach(v -> values.add(v.asString()));
    return values;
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
