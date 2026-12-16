package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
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
import org.springframework.context.annotation.Import;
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
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.workflow.internal.service.ApprovalReminderScheduler;

/** US-16 (TASK-030): overdue approval reminders (AC16.1-AC16.2) and workflow reminder settings. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@Import(RecordedEvents.class)
class ApprovalReminderIntegrationTest extends IntegrationTestSupport {

  private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final AtomicLong SEQ = new AtomicLong(991_000_000_000L);
  private static final String PASSWORD = "reminder-test-password"; // kit:allow-secret

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private ApprovalReminderScheduler scheduler;
  @Autowired private RecordedEvents events;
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
  private ApiClient hrClient;
  private ApiClient managerClient;
  private ApiClient directorClient;
  private ApiClient staffClient;
  private String unpaidTypeId;

  @BeforeEach
  void setUp() {
    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    groupId = organization.groupId();
    admin = login(newAccount(true));
    companyId = newCompany("RM");
    unitId = newUnit(companyId, "Phòng Kỹ thuật");
    hrClient = userWithRole(companyId, "HR");
    manager = newPerson(companyId, unitId, "Nguyễn Quản Lý", "Quản lý", null);
    director = newPerson(companyId, unitId, "Trần Giám Đốc", "Quản lý", null);
    staff = newPerson(companyId, unitId, "Lê Nhân Viên", "Nhân viên", manager.id());
    managerClient = login(manager.email());
    directorClient = login(director.email());
    staffClient = login(staff.email());
    unpaidTypeId = typeId(admin, companyId, "Nghỉ không lương");
  }

  @AfterEach
  void tearDown() {
    clients.forEach(ApiClient::close);
  }

  @Test
  void remindsOnceWhenStepWaitsPastConfiguredHoursIncludingDelegatedApprover() {
    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":8}")
                .statusCode())
        .isEqualTo(200);

    // Delegate manager -> director to ensure reminder targets actual current approver
    LocalDate today = LocalDate.now(VN_ZONE);
    assertThat(
            managerClient
                .post(
                    "/api/v1/companies/" + companyId + "/delegations",
                    "{\"delegateEmployeeId\":\"%s\",\"fromDate\":\"%s\",\"toDate\":\"%s\"}"
                        .formatted(director.id(), today, today.plusDays(2)))
                .statusCode())
        .isEqualTo(201);

    String requestId = submitLeave(staffClient, companyId, unpaidTypeId).get("id").asString();
    int before = events.of(RequestStepOverdue.class).size();

    // 7 hours old -> below 8h threshold -> no reminder
    backdateStepOpenedAt(requestId, 1, 7);
    scheduler.scheduledRun();
    assertThat(events.of(RequestStepOverdue.class)).hasSize(before);

    // 9 hours old -> past 8h threshold -> reminds delegated approver once
    backdateStepOpenedAt(requestId, 1, 9);
    scheduler.scheduledRun();

    List<RequestStepOverdue> emitted = events.of(RequestStepOverdue.class);
    assertThat(emitted).hasSize(before + 1);
    RequestStepOverdue overdue = emitted.get(emitted.size() - 1);
    assertThat(overdue.requestId().toString()).isEqualTo(requestId);
    assertThat(overdue.stepPosition()).isEqualTo(1);
    assertThat(overdue.approverAccountIds()).containsExactly(UUID.fromString(director.accountId()));
    assertThat(overdue.hoursWaiting()).isGreaterThanOrEqualTo(9);

    // Second run must be idempotent (reminded_at already set)
    scheduler.scheduledRun();
    assertThat(events.of(RequestStepOverdue.class)).hasSize(before + 1);
  }

  @Test
  void multiStepMeasuresElapsedTimeFromWhenStepOpenedAndSkipsDecidedRequests() {
    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":8}")
                .statusCode())
        .isEqualTo(200);

    String twoStepType = createTwoStepType(companyId, manager.id(), director.id());
    String reqOverdueStep2 =
        submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
    String reqApprovedEarly =
        submitLeave(staffClient, companyId, unpaidTypeId).get("id").asString();

    // Approve early request before 8h threshold, then backdate its step to 12h ago -> must NOT
    // remind
    assertThat(
            managerClient
                .post("/api/v1/requests/" + reqApprovedEarly + "/approve", "{}")
                .statusCode())
        .isEqualTo(200);
    backdateStepOpenedAt(reqApprovedEarly, 1, 12);

    // Approve step 1 of two-step request, backdate step 2 by 9h -> must remind only director on
    // step 2
    assertThat(
            managerClient
                .post("/api/v1/requests/" + reqOverdueStep2 + "/approve", "{}")
                .statusCode())
        .isEqualTo(200);
    backdateStepOpenedAt(reqOverdueStep2, 2, 9);

    int before = events.of(RequestStepOverdue.class).size();
    scheduler.scheduledRun();

    List<RequestStepOverdue> emitted = events.of(RequestStepOverdue.class);
    assertThat(emitted).hasSize(before + 1);
    RequestStepOverdue last = emitted.get(emitted.size() - 1);
    assertThat(last.requestId().toString()).isEqualTo(reqOverdueStep2);
    assertThat(last.stepPosition()).isEqualTo(2);
    assertThat(last.approverAccountIds()).containsExactly(UUID.fromString(director.accountId()));
  }

  @Test
  void validatesWorkflowSettingsBoundariesPermissionsAndCompanyIsolation() {
    HttpResponse<String> initial =
        hrClient.get("/api/v1/companies/" + companyId + "/workflow-settings");
    assertThat(initial.statusCode()).isEqualTo(200);
    assertThat(read(initial).get("approvalReminderHours").asInt()).isEqualTo(24);

    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":1}")
                .statusCode())
        .isEqualTo(200);
    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":168}")
                .statusCode())
        .isEqualTo(200);
    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":0}")
                .statusCode())
        .isEqualTo(400);
    assertThat(
            hrClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":169}")
                .statusCode())
        .isEqualTo(400);

    assertThat(
            staffClient
                .put(
                    "/api/v1/companies/" + companyId + "/workflow-settings",
                    "{\"approvalReminderHours\":12}")
                .statusCode())
        .isEqualTo(403);

    String otherCompany = newCompany("RMO");
    ApiClient otherHr = userWithRole(otherCompany, "HR");
    assertThat(otherHr.get("/api/v1/companies/" + companyId + "/workflow-settings").statusCode())
        .isEqualTo(404);
  }

  private void backdateStepOpenedAt(String requestId, int stepNumber, int hoursAgo) {
    int updated =
        owner.update(
            "update wf_request_step set opened_at = now() - (? * interval '1 hour')"
                + " where request_id = ?::uuid and position = ?",
            hoursAgo,
            requestId,
            stepNumber - 1);
    assertThat(updated).isEqualTo(1);
  }

  private JsonNode submitLeave(ApiClient client, String company, String typeId) {
    String periodId = fieldId(admin, typeId, "Từ ngày – đến ngày");
    String daysId = fieldId(admin, typeId, "Số ngày nghỉ");
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(periodId, "2026-04-06/2026-04-07");
    values.put(daysId, "2");
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("requestTypeId", typeId);
    body.put("values", values);
    HttpResponse<String> res =
        client.post("/api/v1/companies/" + company + "/requests", write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res);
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
    body.put("name", "Nhắc 2 bước " + UUID.randomUUID().toString().substring(0, 6));
    body.put("description", "Kiểm thử nhắc quá hạn");
    body.put(
        "fields",
        List.of(
            Map.of("label", "Ghi chú", "type", "TEXT", "required", false, "options", List.of())));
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

  private String fieldId(ApiClient client, String typeId, String label) {
    JsonNode type = read(client.get("/api/v1/request-types/" + typeId));
    for (JsonNode f : type.get("fields")) {
      if (f.get("label").asString().equals(label)) {
        return f.get("id").asString();
      }
    }
    throw new AssertionError("Missing field: " + label);
  }

  private String typeId(ApiClient client, String company, String name) {
    for (JsonNode type : read(client.get("/api/v1/companies/" + company + "/request-types"))) {
      if (type.get("name").asString().equals(name)) {
        return type.get("id").asString();
      }
    }
    throw new AssertionError("Missing type: " + name);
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
    String email = "rm-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    assign(account.getId().toString(), company, roleId(company, role));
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

  private ApiClient userWithRole(String company, String role) {
    String email = "rm-role-" + UUID.randomUUID() + "@example.com";
    Account account =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    assign(account.getId().toString(), company, roleId(company, role));
    return login(email);
  }

  private void assign(String accountId, String company, String roleId) {
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, null, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        company,
        accountId,
        roleId);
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
    String email = "rm-admin-" + UUID.randomUUID() + "@example.com";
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
