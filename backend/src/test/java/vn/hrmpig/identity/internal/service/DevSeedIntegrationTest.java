package vn.hrmpig.identity.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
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
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.service.CompanyService;
import vn.hrmpig.shared.devseed.DevSeedContext;
import vn.hrmpig.shared.devseed.DevSeedStep;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * Demo data of the dev environment (TASK-050 AC1, AC2, AC3, AC7) on the real stack. The database is
 * shared by test classes, so the demo data is seeded once (or found from an earlier run) and every
 * assertion is about the two demo companies only.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.seed.demo=true",
      "app.seed.password=" + DevSeedIntegrationTest.SEED_PASSWORD,
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class DevSeedIntegrationTest extends IntegrationTestSupport {

  static final String SEED_PASSWORD =
      "seed-password-for-tests"; // test-only fixture, kit:allow-secret

  private static final List<String> DEMO_COMPANIES = List.of("PIG", "FEED");
  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final String IN_DEMO_COMPANIES =
      " company_id in (select id from org_company where code in ('PIG', 'FEED'))";

  @LocalServerPort private int port;
  @Autowired private DevSeedRunner runner;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private CompanyService companies;
  @Autowired private JsonMapper json;
  @Autowired private Clock clock;
  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  @BeforeEach
  void demoDataSeeded() {
    when(storage.defaultBucket()).thenReturn("hrm-test");
    if (accounts
        .findFirstBySystemAdminTrueAndStatusOrderByCreatedAtAsc(AccountStatus.ACTIVE)
        .isEmpty()) {
      Account admin =
          new Account(
              "seed-admin-" + UUID.randomUUID() + "@example.com",
              passwordEncoder.encode(SEED_PASSWORD),
              AccountStatus.ACTIVE);
      admin.grantSystemAdmin();
      accounts.save(admin);
    }
    if (companyId("PIG") == null) { // other test classes may have filled the database first
      assertThat(runner.seed()).isTrue();
    }
  }

  @Test
  void seedsDemoDataOnEmptyDatabase() {
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      assertThat(company).as(code).isNotNull();
      assertThat(count("select count(*) from org_unit where company_id = ?::uuid", company))
          .isEqualTo(4);
      assertThat(count("select count(*) from iam_role where company_id = ?::uuid", company))
          .isEqualTo(4);
      assertThat(count("select count(*) from emp_employee where company_id = ?::uuid", company))
          .isEqualTo(20);
      // TASK-018: one custom field; 20 first posts + 1 transfer + 1 concurrent post
      assertThat(count("select count(*) from emp_custom_field where company_id = ?::uuid", company))
          .isEqualTo(1);
      assertThat(count("select count(*) from emp_assignment where company_id = ?::uuid", company))
          .isEqualTo(22);
    }
    assertThat(unitDepth("PIG")).isEqualTo(3);
    assertThat(unitDepth("FEED")).isEqualTo(2);
    assertThat(employeeCodes("PIG")).startsWith("PIG00001").endsWith("PIG00020");
    assertThat(employeeCodes("FEED")).startsWith("FED00001").endsWith("FED00020");
    assertThat(
            count(
                "select count(*) from iam_account where status = 'ACTIVE' and (email like"
                    + " '%.pig@hrm.local' or email like '%.feed@hrm.local')"))
        .isEqualTo(8);
    assertThat(
            count(
                "select count(*) from iam_role_assignment ra join iam_account a on a.id ="
                    + " ra.account_id join iam_role r on r.id = ra.role_id where a.email in"
                    + " ('quanly.pig@hrm.local', 'quanly.feed@hrm.local') and r.name = 'Quản lý'"
                    + " and ra.unit_id is not null"))
        .isEqualTo(2);
  }

  @Test
  void seededManagerLogsInAndSeesOwnUnit() {
    managerSeesExactlyTheUnit("PIG", "HN-KD");
    managerSeesExactlyTheUnit("FEED", "BN-SX");
  }

  @Test
  void seededApproversResolveRoutes() {
    for (String code : DEMO_COMPANIES) {
      String suffix = "." + code.toLowerCase(java.util.Locale.ROOT) + "@hrm.local";
      String company = companyId(code);
      // TASK-026: the demo manager heads his unit and manages its staff; the director heads the top
      // unit
      assertThat(
              count(
                  "select count(*) from org_unit u join emp_employee e on e.id = u.head_employee_id"
                      + " where u.company_id = ?::uuid and e.email = ? and u.id = e.unit_id",
                  company,
                  "quanly" + suffix))
          .as(code)
          .isEqualTo(1);
      assertThat(
              count(
                  "select count(*) from org_unit u join emp_employee e on e.id = u.head_employee_id"
                      + " where u.company_id = ?::uuid and e.email = ? and u.parent_id is null",
                  company,
                  "admin" + suffix))
          .as(code)
          .isEqualTo(1);
      assertThat(
              count(
                  "select count(*) from emp_employee s join emp_employee m on m.id = s.manager_id"
                      + " where s.company_id = ?::uuid and m.email = ? and s.unit_id = m.unit_id",
                  company,
                  "quanly" + suffix))
          .as(code)
          .isPositive();
    }
  }

  @Test
  void seededRequestWaitsForManager() {
    for (String code : DEMO_COMPANIES) {
      String suffix = "." + code.toLowerCase(java.util.Locale.ROOT) + "@hrm.local";
      String company = companyId(code);
      assertThat(
              count(
                  "select count(*) from wf_request r"
                      + " join wf_request_approver a"
                      + " on a.request_id = r.id and a.position = r.current_step"
                      + " join iam_account mgr on mgr.id = a.account_id"
                      + " where r.company_id = ?::uuid and r.status = 'PENDING' and mgr.email = ?",
                  company,
                  "quanly" + suffix))
          .as(code)
          .isEqualTo(4);
    }
  }

  @Test
  void seededShiftsAndHolidaysExist() {
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      assertThat(count("select count(*) from att_shift where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(2);
      assertThat(count("select count(*) from att_holiday where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(2);
      assertThat(
              count(
                  "select count(*) from att_shift_assignment where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(1);
      assertThat(count("select count(*) from lv_policy where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(1);
    }
  }

  @Test
  void seededLeaveAttendanceWorkflowAndDocumentsExist() {
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      assertThat(count("select count(*) from lv_balance where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(20);
      assertThat(count("select count(*) from lv_adjustment where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(1);
      assertThat(count("select count(*) from att_punch where company_id = ?::uuid", company))
          .as(code)
          .isPositive();
      // advance requests (TASK-061 AdvanceDevSeed) are counted in seededRequestWaitsForManager
      for (String status : List.of("PENDING", "APPROVED", "REJECTED", "CANCELLED")) {
        assertThat(
                count(
                    "select count(*) from wf_request where company_id = ?::uuid and status = ?"
                        + " and template_code is distinct from 'ADVANCE_PURCHASE'",
                    company,
                    status))
            .as(code + " " + status)
            .isEqualTo(1);
      }
      assertThat(count("select count(*) from doc_folder where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(2);
      assertThat(
              count(
                  "select count(*) from doc_library_document where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(2);
      assertThat(count("select count(*) from doc_file where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(1);
    }
  }

  @Test
  void seededAnnouncementsAndNotificationsRespectCompanyAndUnitScope() {
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      String adminEmail = DevSeedContext.accountEmail("admin", code);
      assertThat(count("select count(*) from ntf_announcement where company_id = ?::uuid", company))
          .as(code)
          .isEqualTo(2);
      assertThat(
              count(
                  "select count(*) from ntf_announcement where company_id = ?::uuid"
                      + " and target_type = 'COMPANY' and target_unit_id is null"
                      + " and recipient_count = 4",
                  company))
          .as(code + " COMPANY")
          .isEqualTo(1);
      assertThat(
              count(
                  "select count(*) from ntf_announcement where company_id = ?::uuid"
                      + " and target_type = 'UNIT' and target_unit_id is not null"
                      + " and recipient_count = 3",
                  company))
          .as(code + " UNIT")
          .isEqualTo(1);
      assertThat(
              count(
                  "select count(*) from ntf_notification where company_id = ?::uuid"
                      + " and kind = 'ANNOUNCEMENT'",
                  company))
          .as(code + " announcement notifications")
          .isEqualTo(7);
      assertThat(
              count(
                  "select count(*) from ntf_notification where company_id = ?::uuid"
                      + " and kind = 'ANNOUNCEMENT' and email_sent_at is null",
                  company))
          .as(code + " no queued email")
          .isZero();
      assertThat(
              count(
                  "select count(*) from ntf_notification n"
                      + " join ntf_announcement a on a.id = n.announcement_id"
                      + " join iam_account acc on acc.id = n.recipient_account_id"
                      + " where n.company_id = ?::uuid and a.target_type = 'UNIT'"
                      + " and acc.email = ?",
                  company,
                  adminEmail))
          .as(code + " admin excluded from UNIT")
          .isZero();
    }

    String pigId = companyId("PIG");
    Map<String, Integer> readCountsByType = new HashMap<>();
    String unitAnnouncementId = null;
    try (ApiClient hr = new ApiClient(port).login("hr.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> response = hr.get("/api/v1/companies/" + pigId + "/announcements");
      assertThat(response.statusCode()).isEqualTo(200);
      JsonNode content = json.readTree(response.body()).get("content");
      assertThat(content).hasSize(2);
      for (JsonNode item : content) {
        String targetType = item.get("targetType").asString();
        readCountsByType.put(targetType, item.get("readCount").asInt());
        if ("UNIT".equals(targetType)) {
          unitAnnouncementId = item.get("id").asString();
        }
      }
    }
    assertThat(readCountsByType).containsEntry("COMPANY", 2).containsEntry("UNIT", 1);
    assertThat(unitAnnouncementId).isNotNull();

    try (ApiClient staff = new ApiClient(port).login("nhanvien.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> annRes = staff.get("/api/v1/companies/" + pigId + "/announcements");
      assertThat(annRes.statusCode()).isEqualTo(200);
      assertThat(json.readTree(annRes.body()).get("content")).hasSize(2);

      HttpResponse<String> ntfRes =
          staff.get("/api/v1/companies/" + pigId + "/notifications?unreadOnly=true");
      assertThat(ntfRes.statusCode()).isEqualTo(200);
      int unreadAnnouncements = 0;
      for (JsonNode item : json.readTree(ntfRes.body()).get("content")) {
        if ("ANNOUNCEMENT".equals(item.get("kind").asString())) {
          unreadAnnouncements++;
        }
      }
      assertThat(unreadAnnouncements).isEqualTo(2);
    }

    try (ApiClient admin = new ApiClient(port).login("admin.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> ntfRes = admin.get("/api/v1/companies/" + pigId + "/notifications");
      assertThat(ntfRes.statusCode()).isEqualTo(200);
      Set<String> seenAnnouncementIds = new HashSet<>();
      for (JsonNode item : json.readTree(ntfRes.body()).get("content")) {
        if ("ANNOUNCEMENT".equals(item.get("kind").asString())) {
          seenAnnouncementIds.add(item.get("announcementId").asString());
        }
      }
      assertThat(seenAnnouncementIds).hasSize(1).doesNotContain(unitAnnouncementId);
    }
  }

  @Test
  void seededDraftTimesheetCoversPreviousMonthForDemoCompanies() {
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    YearMonth prevMonth = YearMonth.from(today).minusMonths(1);
    String prevMonthFirstDay = prevMonth.atDay(1).toString();
    String twoMonthsAgo = today.minusMonths(2).toString();
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      assertThat(
              count(
                  "select count(*) from att_timesheet where company_id = ?::uuid"
                      + " and month = ?::date and status = 'DRAFT'",
                  company,
                  prevMonthFirstDay))
          .as(code + " draft timesheet")
          .isEqualTo(1);
      assertThat(
              count(
                  "select count(*) from att_timesheet_day d"
                      + " join att_timesheet t on t.id = d.timesheet_id"
                      + " where t.company_id = ?::uuid and t.month = ?::date"
                      + " and d.work_units > 0",
                  company,
                  prevMonthFirstDay))
          .as(code + " worked days")
          .isPositive();
      assertThat(
              count(
                  "select count(*) from att_timesheet_day d"
                      + " join att_timesheet t on t.id = d.timesheet_id"
                      + " where t.company_id = ?::uuid and t.month = ?::date"
                      + " and (d.late_minutes > 0 or d.early_minutes > 0)",
                  company,
                  prevMonthFirstDay))
          .as(code + " late or early days")
          .isPositive();
      assertThat(
              count(
                  "select count(*) from att_shift_assignment where company_id = ?::uuid"
                      + " and from_date <= ?::date",
                  company,
                  twoMonthsAgo))
          .as(code + " shift assignment covers 2-month window")
          .isEqualTo(1);
    }

    String pigId = companyId("PIG");
    try (ApiClient hr = new ApiClient(port).login("hr.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> response =
          hr.get("/api/v1/companies/" + pigId + "/timesheets/" + prevMonth);
      assertThat(response.statusCode()).isEqualTo(200);
      JsonNode body = json.readTree(response.body());
      assertThat(body.get("status").asString()).isEqualTo("DRAFT");
      assertThat(body.get("rows").size()).isPositive();
    }
  }

  @Test
  void seededUpcomingDelegationVisibleWithoutRedirectingCurrentRequests() {
    LocalDate today = LocalDate.now(clock.withZone(VN_ZONE));
    String fromDate = today.plusDays(14).toString();
    String toDate = today.plusDays(17).toString();
    for (String code : DEMO_COMPANIES) {
      String company = companyId(code);
      assertThat(
              count(
                  "select count(*) from wf_delegation where company_id = ?::uuid"
                      + " and status = 'ACTIVE' and from_date = ?::date and to_date = ?::date",
                  company,
                  fromDate,
                  toDate))
          .as(code + " upcoming delegation")
          .isEqualTo(1);
    }

    String pigId = companyId("PIG");
    try (ApiClient manager = new ApiClient(port).login("quanly.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> response = manager.get("/api/v1/companies/" + pigId + "/delegations");
      assertThat(response.statusCode()).isEqualTo(200);
      JsonNode given = json.readTree(response.body()).get("given");
      assertThat(given).hasSize(1);
      assertThat(given.get(0).get("status").asString()).isEqualTo("ACTIVE");
      assertThat(given.get(0).get("fromDate").asString()).isEqualTo(fromDate);
      assertThat(given.get(0).get("toDate").asString()).isEqualTo(toDate);
    }

    try (ApiClient hr = new ApiClient(port).login("hr.pig@hrm.local", SEED_PASSWORD)) {
      HttpResponse<String> response = hr.get("/api/v1/companies/" + pigId + "/delegations");
      assertThat(response.statusCode()).isEqualTo(200);
      JsonNode received = json.readTree(response.body()).get("received");
      assertThat(received).hasSize(1);
      assertThat(received.get(0).get("status").asString()).isEqualTo("ACTIVE");
      assertThat(received.get(0).get("fromDate").asString()).isEqualTo(fromDate);
      assertThat(received.get(0).get("toDate").asString()).isEqualTo(toDate);
    }
  }

  private void managerSeesExactlyTheUnit(String company, String unitCode) {
    Set<String> expected =
        new HashSet<>(
            owner()
                .queryForList(
                    "select e.id::text from emp_employee e join org_unit u on u.id = e.unit_id"
                        + " where u.unit_path like (select unit_path from org_unit where code ="
                        + " ? and company_id = (select id from org_company where code = ?)) || '%'",
                    String.class, unitCode, company));
    String managerEmail = "quanly." + company.toLowerCase(Locale.ROOT) + "@hrm.local";
    String ownRecord =
        owner()
            .queryForObject(
                "select id::text from emp_employee where email = ?", String.class, managerEmail);
    assertThat(expected).as("the manager works in the unit he leads").contains(ownRecord);

    try (ApiClient manager = new ApiClient(port).login(managerEmail, SEED_PASSWORD)) {
      JsonNode page = json.readTree(manager.get("/api/v1/employees?size=100").body());

      Set<String> seen = new HashSet<>();
      page.get("content").forEach(e -> seen.add(e.get("id").asString()));
      assertThat(seen).as(company).isEqualTo(expected);
    }
  }

  @Test
  void seededSensitiveFieldsAreEncryptedAuditedAndLinked() {
    assertThat(
            count(
                "select count(*) from emp_employee where"
                    + IN_DEMO_COMPANIES
                    + " and (encode(national_id, 'escape') ~ '^[0-9]{12}$'"
                    + " or octet_length(national_id) <= 12"
                    + " or encode(bank_account, 'escape') ~ '^[0-9]+$')"))
        .isZero();
    assertThat(
            count(
                "select count(*) from audit_log where action = 'CREATE' and entity_id in"
                    + " (select id from emp_employee where"
                    + IN_DEMO_COMPANIES
                    + ")"))
        .isEqualTo(40);
    assertThat(
            count(
                "select count(*) from emp_employee e join iam_account a on a.id = e.account_id"
                    + " where lower(a.email) = lower(e.email) and e."
                    + IN_DEMO_COMPANIES.strip()))
        .isEqualTo(8);
  }

  @Test
  void skipsWhenCompaniesExist() {
    List<Long> before = totals();

    runner.run(null);

    assertThat(totals()).isEqualTo(before);
  }

  @Test
  void rollsBackWhenStepFails() {
    String code = "RB" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    DevSeedStep creates =
        step(10, ctx -> companies.create(new CompanyRequest(code, code, code, null, null, null)));
    DevSeedStep fails =
        step(
            20,
            ctx -> {
              throw new IllegalStateException("seed step failed on purpose");
            });

    boolean seeded = runner.seed(List.of(creates, fails));

    assertThat(seeded).isFalse();
    assertThat(companyId(code)).isNull();
  }

  private List<Long> totals() {
    return List.of(
        count("select count(*) from org_company"),
        count("select count(*) from org_unit"),
        count("select count(*) from iam_account"),
        count("select count(*) from emp_employee"),
        count("select count(*) from lv_balance"),
        count("select count(*) from att_punch"),
        count("select count(*) from att_timesheet"),
        count("select count(*) from wf_request"),
        count("select count(*) from wf_delegation"),
        count("select count(*) from doc_folder"),
        count("select count(*) from ntf_announcement"),
        count("select count(*) from ntf_notification where kind = 'ANNOUNCEMENT'"));
  }

  private static DevSeedStep step(int order, Consumer<DevSeedContext> work) {
    return new DevSeedStep() {
      @Override
      public int order() {
        return order;
      }

      @Override
      public void seed(DevSeedContext context) {
        work.accept(context);
      }
    };
  }

  private static String companyId(String code) {
    List<String> ids =
        owner().queryForList("select id::text from org_company where code = ?", String.class, code);
    return ids.isEmpty() ? null : ids.getFirst();
  }

  private static long unitDepth(String companyCode) {
    return count(
        "select max(array_length(string_to_array(trim(both '/' from unit_path), '/'), 1)) from"
            + " org_unit where company_id = (select id from org_company where code = ?)",
        companyCode);
  }

  private static List<String> employeeCodes(String companyCode) {
    return owner()
        .queryForList(
            "select code from emp_employee where company_id = (select id from org_company where"
                + " code = ?) order by code",
            String.class,
            companyCode);
  }

  private static long count(String sql, Object... args) {
    Long value = owner().queryForObject(sql, Long.class, args);
    return value == null ? 0 : value;
  }

  private static JdbcTemplate owner() {
    return new JdbcTemplate(
        new DriverManagerDataSource(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
  }
}
