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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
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
  private static final String PASSWORD = "notification-test-password"; // kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private ApprovalReminderScheduler reminderScheduler;
  @Autowired private FailedEventPublications failed;
  @MockitoBean private JavaMailSender mail;

  private JdbcTemplate owner;
  private UUID groupId;
  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;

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
    groupId = organization.groupId();
    admin = login(newAccount(true));
    companyId = newCompany("NT");
    unitId = newUnit(companyId, "Phòng Sản phẩm");
    manager = newPerson(companyId, unitId, "Trần Quản Lý", "Quản lý", null);
    director = newPerson(companyId, unitId, "Lê Giám Đốc", "Quản lý", null);
    staff = newPerson(companyId, unitId, "Phạm Nhân Viên", "Nhân viên", manager.id());
    managerClient = login(manager.email());
    directorClient = login(director.email());
    staffClient = login(staff.email());
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
  }

  @Test
  void workflowEventsCreateInAppAndEmailNotificationsAndMarkReadUpdatesCount() {
    String twoStepType = createTwoStepType(companyId, manager.id(), director.id());

    // 1. Submit -> manager receives REQUEST_ASSIGNED
    String req1 = submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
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
    String req2 = submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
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
    assertThat(read(readAll).get("updated").asInt()).isGreaterThanOrEqualTo(1);
    assertThat(unreadCount(staffClient, companyId)).isZero();

    String otherCompany = newCompany("NTO");
    String otherUnit = newUnit(otherCompany, "Khác");
    Person outsider = newPerson(otherCompany, otherUnit, "Ngoài", "Nhân viên", null);
    ApiClient outsiderClient = login(outsider.email());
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

    String twoStepType = createTwoStepType(companyId, manager.id(), director.id());
    String reqId = submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();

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
    return read(res);
  }

  private long unreadCount(ApiClient client, String company) {
    HttpResponse<String> res =
        client.get("/api/v1/companies/" + company + "/notifications/unread-count");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    return read(res).get("count").asLong();
  }

  private JsonNode submitTextRequest(ApiClient client, String company, String typeId) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", Map.of());
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + company + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
  }

  private String createTwoStepType(String company, String emp1, String emp2) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", "Thông báo đơn " + UUID.randomUUID().toString().substring(0, 6));
    body.put("description", "Kiểm thử thông báo");
    body.put(
        "fields",
        List.of(
            Map.of("label", "Nội dung", "type", "TEXT", "required", false, "options", List.of())));
    body.put(
        "steps",
        List.of(
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp1),
            Map.of("approverKind", "EMPLOYEE", "approverEmployeeId", emp2)));
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + company + "/request-types", write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String id = read(created).get("id").asString();
    long version = read(created).get("version").asLong();
    HttpResponse<String> activated =
        admin.post("/api/v1/request-types/" + id + "/activate", "{\"version\":" + version + "}");
    assertThat(activated.statusCode()).as(activated.body()).isEqualTo(200);
    return id;
  }

  private String newCompany(String prefix) {
    long seq = SEQ.incrementAndGet();
    String code = prefix + (seq % 100000);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            "{\"code\":\"%s\",\"name\":\"Công ty %s\",\"employeeCodePrefix\":\"%s\"}"
                .formatted(code, code, code));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private String newUnit(String company, String name) {
    String code = "U" + (SEQ.incrementAndGet() % 1_000_000L);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + company + "/units",
            "{\"code\":\"%s\",\"name\":\"%s\",\"type\":\"DEPARTMENT\"}".formatted(code, name));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private Person newPerson(
      String company, String unit, String fullName, String role, String managerId) {
    String email = "nt-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, null, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        company,
        account.getId().toString(),
        roleId(company, role));
    Map<String, Object> p = new LinkedHashMap<>();
    p.put("companyId", company);
    p.put("unitId", unit);
    p.put("fullName", fullName);
    p.put("dateOfBirth", "1991-04-01");
    p.put("gender", "MALE");
    p.put("nationalId", String.format("%012d", SEQ.incrementAndGet()));
    p.put("phone", "0912345678");
    p.put("email", email);
    p.put("hireDate", "2024-01-02");
    p.put("jobTitle", role);
    p.put("managerId", managerId);
    HttpResponse<String> created = admin.post("/api/v1/employees", write(p));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return new Person(read(created).get("id").asString(), account.getId().toString(), email);
  }

  private String roleId(String company, String name) {
    for (JsonNode role : read(admin.get("/api/v1/companies/" + company + "/roles"))) {
      if (role.get("name").asString().equals(name)) {
        return role.get("id").asString();
      }
    }
    throw new AssertionError("Missing role: " + name);
  }

  private String newAccount(boolean systemAdmin) {
    String email = "nt-admin-" + UUID.randomUUID() + "@example.com";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (systemAdmin) {
      account.grantSystemAdmin();
    }
    accounts.save(account);
    return email;
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private JsonNode read(HttpResponse<String> response) {
    return json.readTree(response.body());
  }

  private String write(Object body) {
    return json.writeValueAsString(body);
  }

  private record Person(String id, String accountId, String email) {}
}
