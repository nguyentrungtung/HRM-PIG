package vn.hrmpig.attendance;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.internal.service.punch.PunchLocationPurgeScheduler;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * US-52 / AC4 / ADR-0015 (TASK-073): monthly job clears IP and GPS coordinates from {@code
 * att_punch} for timesheets closed more than 12 months ago while preserving punch timestamps and
 * skipping draft or recently closed timesheets.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class PunchLocationPurgeIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(915_000_000_000L);
  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private PunchLocationPurgeScheduler scheduler;
  @MockitoBean private JavaMailSender mail;

  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String employeeId;

  @BeforeEach
  void setUp() {
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    owner = HrFixture.owner();
    companyId = fx.newCompany("PL" + HrFixture.suffix().substring(0, 6));
    String unitId = fx.newUnit(companyId, "UP" + HrFixture.suffix(), "Phòng Vận hành");
    Map<String, Object> empBody =
        HrFixture.profile(
            companyId,
            unitId,
            String.format("%012d", SEQ.incrementAndGet()),
            "punch-" + SEQ.incrementAndGet() + "@example.com");
    empBody.put("hireDate", "2020-01-01");
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(empBody));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    employeeId = fx.read(created).get("id").asString();
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void purgesIpAndGpsForTimesheetsClosedOverTwelveMonthsAgo() {
    Instant now = Instant.now();
    ZonedDateTime vnNow = ZonedDateTime.ofInstant(now, VN);
    LocalDate month13Ago = vnNow.minusMonths(13).toLocalDate().withDayOfMonth(1);
    Instant closed13Ago = vnNow.minusMonths(13).toInstant();

    insertTimesheet(month13Ago, "CLOSED", closed13Ago);
    LocalDate workDate = month13Ago.plusDays(4);
    Instant punchedAt = workDate.atTime(8, 15).atZone(VN).toInstant();
    UUID punchId = insertPunch(workDate, punchedAt, "203.0.113.10", 10.7769, 106.7009);

    int purged = scheduler.purgeExpiredLocations(now);
    assertThat(purged).isGreaterThanOrEqualTo(1);

    Map<String, Object> row =
        owner.queryForMap(
            "select client_ip, latitude, longitude, punched_at, work_date, source from att_punch"
                + " where id = ?::uuid",
            punchId.toString());
    assertThat(row.get("client_ip")).isNull();
    assertThat(row.get("latitude")).isNull();
    assertThat(row.get("longitude")).isNull();
    assertThat(((Timestamp) row.get("punched_at")).toInstant()).isEqualTo(punchedAt);
    assertThat(row.get("work_date").toString()).isEqualTo(workDate.toString());
    assertThat(row.get("source")).isEqualTo("WEB");

    Integer auditCount =
        owner.queryForObject(
            "select count(*) from audit_log where company_id = ?::uuid and entity_type ="
                + " 'ATTENDANCE_PUNCH'",
            Integer.class,
            companyId);
    assertThat(auditCount).isGreaterThanOrEqualTo(1);
  }

  @Test
  void keepsLocationsWithinTwelveMonthsOrDraftAndIsIdempotent() {
    Instant now = Instant.now();
    ZonedDateTime vnNow = ZonedDateTime.ofInstant(now, VN);

    // Closed 14m ago -> should purge even via scheduledRun()
    LocalDate oldClosedMonth = vnNow.minusMonths(14).toLocalDate().withDayOfMonth(1);
    insertTimesheet(oldClosedMonth, "CLOSED", vnNow.minusMonths(14).toInstant());
    final UUID oldPunch =
        insertPunch(
            oldClosedMonth.plusDays(1),
            oldClosedMonth.plusDays(1).atTime(8, 0).atZone(VN).toInstant(),
            "198.51.100.1",
            10.8,
            106.6);

    // Closed 12m boundary (tested deterministically with fixedNow) and 11m ago -> should NOT purge
    LocalDate exact12Month = vnNow.minusMonths(12).toLocalDate().withDayOfMonth(1);
    Instant exact12ClosedAt = vnNow.minusMonths(12).toInstant();
    insertTimesheet(exact12Month, "CLOSED", exact12ClosedAt);
    final UUID exact12Punch =
        insertPunch(
            exact12Month.plusDays(2),
            exact12Month.plusDays(2).atTime(8, 0).atZone(VN).toInstant(),
            "198.51.100.2",
            10.81,
            106.61);

    LocalDate recent11Month = vnNow.minusMonths(11).toLocalDate().withDayOfMonth(1);
    insertTimesheet(recent11Month, "CLOSED", vnNow.minusMonths(11).toInstant());
    final UUID recent11Punch =
        insertPunch(
            recent11Month.plusDays(2),
            recent11Month.plusDays(2).atTime(8, 0).atZone(VN).toInstant(),
            "198.51.100.3",
            10.82,
            106.62);

    // DRAFT timesheet (or reopened) with punch > 13m ago -> should NOT purge
    LocalDate draftMonth = vnNow.minusMonths(15).toLocalDate().withDayOfMonth(1);
    insertTimesheet(draftMonth, "DRAFT", null);
    final UUID draftPunch =
        insertPunch(
            draftMonth.plusDays(3),
            draftMonth.plusDays(3).atTime(8, 0).atZone(VN).toInstant(),
            "198.51.100.4",
            10.83,
            106.63);

    // Exact boundary check at fixed `now`: closedAt == now - 12m must NOT be purged
    scheduler.purgeExpiredLocations(now);
    assertThat(clientIpOf(oldPunch)).isNull();
    assertThat(clientIpOf(exact12Punch)).isEqualTo("198.51.100.2");
    assertThat(clientIpOf(recent11Punch)).isEqualTo("198.51.100.3");
    assertThat(clientIpOf(draftPunch)).isEqualTo("198.51.100.4");

    // Second run is idempotent -> 0 updates
    int secondRun = scheduler.purgeExpiredLocations(now);
    assertThat(secondRun).isZero();

    // Also verify scheduledRun() entry point with TransactionTemplate directly (LESSONS.md #36)
    LocalDate olderMonth = vnNow.minusMonths(16).toLocalDate().withDayOfMonth(1);
    insertTimesheet(olderMonth, "CLOSED", vnNow.minusMonths(16).toInstant());
    UUID scheduledPunch =
        insertPunch(
            olderMonth.plusDays(1),
            olderMonth.plusDays(1).atTime(9, 0).atZone(VN).toInstant(),
            "198.51.100.5",
            10.84,
            106.64);
    scheduler.scheduledRun();
    assertThat(clientIpOf(scheduledPunch)).isNull();
    assertThat(clientIpOf(recent11Punch)).isEqualTo("198.51.100.3");
    assertThat(clientIpOf(draftPunch)).isEqualTo("198.51.100.4");
  }

  private void insertTimesheet(LocalDate month, String status, Instant closedAt) {
    owner.update(
        "insert into att_timesheet (id, group_id, company_id, month, status, closed_at, created_at,"
            + " updated_at, version) values (?::uuid, ?, ?::uuid, ?, ?, ?, now(), now(), 0)",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        month,
        status,
        closedAt == null ? null : Timestamp.from(closedAt));
  }

  private UUID insertPunch(
      LocalDate workDate, Instant punchedAt, String clientIp, double lat, double lng) {
    UUID id = UUID.randomUUID();
    owner.update(
        "insert into att_punch (id, group_id, company_id, employee_id, punched_at, work_date,"
            + " source, client_ip, latitude, longitude, created_at) values (?::uuid, ?, ?::uuid,"
            + " ?::uuid, ?, ?, 'WEB', ?, ?, ?, now())",
        id.toString(),
        organization.groupId(),
        companyId,
        employeeId,
        Timestamp.from(punchedAt),
        workDate,
        clientIp,
        lat,
        lng);
    return id;
  }

  private String clientIpOf(UUID punchId) {
    return owner.queryForObject(
        "select client_ip from att_punch where id = ?::uuid", String.class, punchId.toString());
  }
}
