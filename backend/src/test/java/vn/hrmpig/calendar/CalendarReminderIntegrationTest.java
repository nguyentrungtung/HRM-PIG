package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.calendar.internal.service.CalendarReminderScheduler;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;

/**
 * US-44 / FR-54 / BR-36 (TASK-069): scheduled calendar event reminders, notification + SMTP
 * delivery, recurrence reminder progression, idempotency, and outbox SMTP retry.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class CalendarReminderIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(904_000_000_000L);
  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private CalendarReminderScheduler scheduler;
  @Autowired private FailedEventPublications failed;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private WorkflowNotificationFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String warehouseUnitId;
  private String accountingUnitId;

  private Person hr;
  private Person khoLead;
  private Person khoSubStaff;
  private Person accountant;

  private ApiClient hrClient;
  private ApiClient khoLeadClient;
  private ApiClient khoSubClient;
  private ApiClient accountantClient;

  @BeforeEach
  void setUp() {
    reset(mail, scanner, storage);
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));

    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    owner.update("delete from cal_event");
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "calrem");
    companyId = fx.newCompany("CLR");
    warehouseUnitId = fx.newUnit(companyId, "Phòng Kho", null);
    final String warehouseSubUnitId = fx.newUnit(companyId, "Tổ Xuất Nhập", warehouseUnitId);
    accountingUnitId = fx.newUnit(companyId, "Phòng Kế toán", null);

    hr = fx.newPerson(companyId, accountingUnitId, "Nguyễn HR", "HR", true);
    khoLead = fx.newPerson(companyId, warehouseUnitId, "Trần Trưởng Kho", "Nhân viên", true);
    khoSubStaff = fx.newPerson(companyId, warehouseSubUnitId, "Lê Thủ Kho", "Nhân viên", true);
    fx.newPerson(companyId, warehouseSubUnitId, "Vũ Đã Nghỉ", "Nhân viên", false);
    accountant = fx.newPerson(companyId, accountingUnitId, "Phạm Kế Toán", "Nhân viên", true);

    hrClient = fx.login(hr.email());
    khoLeadClient = fx.login(khoLead.email());
    khoSubClient = fx.login(khoSubStaff.email());
    accountantClient = fx.login(accountant.email());
  }

  @AfterEach
  void tearDown() {
    if (owner != null) {
      owner.update("delete from cal_event");
    }
    fx.close();
  }

  @Test
  void remindsUnitSubtreeInviteesInAppAndByEmailAtConfiguredMinutesBefore() {
    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events",
            fx.write(
                Map.of(
                    "scope",
                    "COMPANY",
                    "title",
                    "Đào tạo PCCC",
                    "location",
                    "Sân kho",
                    "startAt",
                    vn(2026, 3, 15, 14, 0),
                    "endAt",
                    vn(2026, 3, 15, 15, 0),
                    "remindMinutesBefore",
                    30,
                    "audienceType",
                    "TARGETED",
                    "unitIds",
                    List.of(warehouseUnitId))));
    assertThat(created.statusCode()).isEqualTo(201);
    final String eventId = fx.read(created).get("id").asString();

    // Too early at 13:29 -> no reminder dispatched
    assertThat(scheduler.scanReminders(vn(2026, 3, 15, 13, 29))).isZero();

    clearInvocations(mail);
    int dispatched = scheduler.scanReminders(vn(2026, 3, 15, 13, 30));
    assertThat(dispatched).isEqualTo(1);

    // Wait for async outbox listeners (EventReminderDue -> NotificationEmailRequested -> SMTP)
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode leadNotifs =
              fx.read(khoLeadClient.get("/api/v1/companies/" + companyId + "/notifications"))
                  .get("content");
          JsonNode subNotifs =
              fx.read(khoSubClient.get("/api/v1/companies/" + companyId + "/notifications"))
                  .get("content");
          assertThat(leadNotifs).hasSize(1);
          assertThat(subNotifs).hasSize(1);
          assertThat(leadNotifs.get(0).get("kind").asString()).isEqualTo("EVENT_REMINDER");
          assertThat(leadNotifs.get(0).get("link").asString())
              .isEqualTo("/calendar?date=2026-03-15&eventId=" + eventId);

          ArgumentCaptor<SimpleMailMessage> captor =
              ArgumentCaptor.forClass(SimpleMailMessage.class);
          verify(mail, atLeastOnce()).send(captor.capture());
          List<String> sentTo = new ArrayList<>();
          for (SimpleMailMessage msg : captor.getAllValues()) {
            if (msg.getTo() != null) {
              sentTo.addAll(List.of(msg.getTo()));
            }
          }
          assertThat(sentTo).contains(khoLead.email(), khoSubStaff.email());
          assertThat(sentTo).doesNotContain(accountant.email());
        });

    // Accountant received nothing
    assertThat(
            fx.read(accountantClient.get("/api/v1/companies/" + companyId + "/notifications"))
                .get("content"))
        .isEmpty();

    // Re-running at 13:31 is idempotent (no duplicate reminder)
    assertThat(scheduler.scanReminders(vn(2026, 3, 15, 13, 31))).isZero();
  }

  @Test
  void remindersAreIdempotentAcrossRepeatsAndSurviveSmtpFailure() {
    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events",
            fx.write(
                Map.of(
                    "scope",
                    "COMPANY",
                    "title",
                    "Giao ban kho",
                    "startAt",
                    vn(2026, 3, 2, 9, 0),
                    "endAt",
                    vn(2026, 3, 2, 9, 30),
                    "recurrenceRule",
                    "WEEKLY",
                    "remindMinutesBefore",
                    15,
                    "audienceType",
                    "TARGETED",
                    "unitIds",
                    List.of(warehouseUnitId))));
    assertThat(created.statusCode()).isEqualTo(201);

    // Week 1: simulate SMTP down -> in-app still appears immediately, email retried via outbox
    doThrow(new MailSendException("SMTP down")).when(mail).send(any(SimpleMailMessage.class));
    assertThat(scheduler.scanReminders(vn(2026, 3, 2, 8, 45))).isEqualTo(1);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(khoLeadClient.get("/api/v1/companies/" + companyId + "/notifications"))
                        .get("content"))
                .hasSize(1));

    // Recover SMTP and trigger outbox retry
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> verify(mail, atLeastOnce()).send(any(SimpleMailMessage.class)));

    // Repeating scan in week 1 sends nothing more; week 2 fires once
    assertThat(scheduler.scanReminders(vn(2026, 3, 2, 8, 46))).isZero();
    assertThat(scheduler.scanReminders(vn(2026, 3, 9, 8, 45))).isEqualTo(1);
    assertThat(scheduler.scanReminders(vn(2026, 3, 9, 8, 46))).isZero();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(khoLeadClient.get("/api/v1/companies/" + companyId + "/notifications"))
                        .get("content"))
                .hasSize(2));
  }

  private static Instant vn(int year, int month, int day, int hour, int minute) {
    return LocalDateTime.of(year, month, day, hour, minute).atZone(VN).toInstant();
  }
}
