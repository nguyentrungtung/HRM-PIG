package vn.hrmpig.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;

import java.net.http.HttpResponse;
import java.time.Duration;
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
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;
import vn.hrmpig.workflow.internal.service.ApprovalReminderScheduler;

/** US-15/US-16/BR-19 (TASK-030): workflow notifications, read actions, and outbox email retry. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class NotificationIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(992_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private ApprovalReminderScheduler reminderScheduler;
  @Autowired private FailedEventPublications failed;
  @MockitoBean private JavaMailSender mail;

  private JdbcTemplate owner;
  private WorkflowNotificationFixture fx;

  private String companyId;
  private String unitId;
  private Person manager;
  private Person director;
  private Person staff;
  private ApiClient managerClient;
  private ApiClient directorClient;
  private ApiClient staffClient;

  @BeforeEach
  void setUp() {
    reset(mail);
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "nt");
    companyId = fx.newCompany("NT");
    unitId = fx.newUnit(companyId, "Phòng Sản phẩm");
    manager = fx.newPerson(companyId, unitId, "Trần Quản Lý", "Quản lý", null);
    director = fx.newPerson(companyId, unitId, "Lê Giám Đốc", "Quản lý", null);
    staff = fx.newPerson(companyId, unitId, "Phạm Nhân Viên", "Nhân viên", manager.id());
    managerClient = fx.login(manager.email());
    directorClient = fx.login(director.email());
    staffClient = fx.login(staff.email());
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void workflowEventsCreateInAppAndEmailNotificationsAndMarkReadUpdatesCount() {
    String twoStepType = fx.createTwoStepType(companyId, manager.id(), director.id());

    // 1. Submit -> manager receives REQUEST_ASSIGNED
    String req1 = fx.submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode list = listNotifications(managerClient, companyId, false);
          assertThat(list.get("content"))
              .anySatisfy(n -> {
                assertThat(n.get("kind").asString()).isEqualTo("REQUEST_ASSIGNED");
                assertThat(n.get("referenceId").asString()).isEqualTo(req1);
              });
        });

    // 2. Step 1 approved -> director receives REQUEST_ASSIGNED; final approve -> staff APPROVED
    assertThat(managerClient.post("/api/v1/requests/" + req1 + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(listNotifications(directorClient, companyId, false).get("content"))
                .anySatisfy(n -> {
                  assertThat(n.get("kind").asString()).isEqualTo("REQUEST_ASSIGNED");
                  assertThat(n.get("referenceId").asString()).isEqualTo(req1);
                }));

    assertThat(directorClient.post("/api/v1/requests/" + req1 + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(listNotifications(staffClient, companyId, false).get("content"))
                .anySatisfy(n -> {
                  assertThat(n.get("kind").asString()).isEqualTo("REQUEST_APPROVED");
                  assertThat(n.get("referenceId").asString()).isEqualTo(req1);
                }));

    // 3. Reject + overdue reminder
    String req2 = fx.submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(
            () -> assertThat(unreadCount(managerClient, companyId)).isGreaterThanOrEqualTo(2));

    owner.update(
        "update wf_request_step set opened_at = now() - interval '25 hours'"
            + " where request_id = ?::uuid and position = 0",
        req2);
    reminderScheduler.scheduledRun();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(listNotifications(managerClient, companyId, false).get("content"))
                .anySatisfy(n -> {
                  assertThat(n.get("kind").asString()).isEqualTo("REQUEST_REMINDER");
                  assertThat(n.get("referenceId").asString()).isEqualTo(req2);
                }));

    assertThat(
            managerClient
                .post("/api/v1/requests/" + req2 + "/reject", "{\"reason\":\"Chưa phù hợp\"}")
                .statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(listNotifications(staffClient, companyId, false).get("content"))
                .anySatisfy(n -> {
                  assertThat(n.get("kind").asString()).isEqualTo("REQUEST_REJECTED");
                  assertThat(n.get("body").asString()).contains("Chưa phù hợp");
                }));

    // 4. Read / stranger forbidden / read-all / company isolation
    JsonNode staffList = listNotifications(staffClient, companyId, true);
    assertThat(staffList.get("content").size()).isGreaterThanOrEqualTo(2);
    String notifId = staffList.get("content").get(0).get("id").asString();

    assertThat(managerClient.post("/api/v1/notifications/" + notifId + "/read", "{}").statusCode())
        .isEqualTo(403);
    assertThat(staffClient.post("/api/v1/notifications/" + notifId + "/read", "{}").statusCode())
        .isEqualTo(200);
    assertThat(unreadCount(staffClient, companyId)).isGreaterThanOrEqualTo(1);

    HttpResponse<String> readAll =
        staffClient.post("/api/v1/companies/" + companyId + "/notifications/read-all", "{}");
    assertThat(readAll.statusCode()).isEqualTo(200);
    assertThat(fx.read(readAll).get("updated").asInt()).isGreaterThanOrEqualTo(1);
    assertThat(unreadCount(staffClient, companyId)).isZero();

    String otherCompany = fx.newCompany("NTO");
    String otherUnit = fx.newUnit(otherCompany, "Khác");
    Person outsider = fx.newPerson(otherCompany, otherUnit, "Ngoài", "Nhân viên", null);
    ApiClient outsiderClient = fx.login(outsider.email());
    assertThat(outsiderClient.get("/api/v1/companies/" + companyId + "/notifications").statusCode())
        .isEqualTo(404);
    assertThat(outsiderClient.post("/api/v1/notifications/" + notifId + "/read", "{}").statusCode())
        .isEqualTo(404);
  }

  @Test
  void smtpFailureStillShowsInAppNotificationAndRetriesEmailViaOutbox() {
    doThrow(new MailSendException("SMTP unavailable"))
        .when(mail)
        .send(any(SimpleMailMessage.class));

    String twoStepType = fx.createTwoStepType(companyId, manager.id(), director.id());
    String reqId = fx.submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();

    // In-app notification must appear immediately even though SMTP fails
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode list = listNotifications(managerClient, companyId, false);
          assertThat(list.get("content"))
              .anySatisfy(n -> {
                assertThat(n.get("kind").asString()).isEqualTo("REQUEST_ASSIGNED");
                assertThat(n.get("referenceId").asString()).isEqualTo(reqId);
              });
        });

    String notifId =
        listNotifications(managerClient, companyId, false)
            .get("content")
            .get(0)
            .get("id")
            .asString();
    assertThat(emailSentAt(notifId)).isNull();

    // Recover SMTP and trigger outbox retry
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> assertThat(emailSentAt(notifId)).isNotNull());

    ArgumentCaptor<SimpleMailMessage> sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
    verify(mail, atLeastOnce()).send(sent.capture());
    assertThat(sent.getAllValues())
        .anySatisfy(m -> assertThat(m.getTo()).contains(manager.email()));
  }

  private String emailSentAt(String notificationId) {
    return owner.queryForObject(
        "select email_sent_at::text from ntf_notification where id = ?::uuid",
        String.class,
        notificationId);
  }

  private JsonNode listNotifications(ApiClient client, String company, boolean unreadOnly) {
    HttpResponse<String> res =
        client.get(
            "/api/v1/companies/"
                + company
                + "/notifications?unreadOnly="
                + unreadOnly
                + "&page=0&size=20");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return fx.read(res);
  }

  private long unreadCount(ApiClient client, String company) {
    HttpResponse<String> res =
        client.get("/api/v1/companies/" + company + "/notifications/unread-count");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return fx.read(res).get("count").asLong();
  }
}
