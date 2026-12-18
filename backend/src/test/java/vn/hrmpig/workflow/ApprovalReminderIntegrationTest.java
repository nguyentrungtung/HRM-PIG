package vn.hrmpig.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;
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
  private static final AtomicLong SEQ = new AtomicLong(812_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private ApprovalReminderScheduler scheduler;
  @Autowired private RecordedEvents events;
  @MockitoBean private JavaMailSender mail;

  private JdbcTemplate owner;
  private WorkflowNotificationFixture fx;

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
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "rm");
    companyId = fx.newCompany("RM");
    unitId = fx.newUnit(companyId, "Phòng Kỹ thuật");
    hrClient = fx.userWithRole(companyId, "HR");
    manager = fx.newPerson(companyId, unitId, "Nguyễn Quản Lý", "Quản lý", null);
    director = fx.newPerson(companyId, unitId, "Trần Giám Đốc", "Quản lý", null);
    staff = fx.newPerson(companyId, unitId, "Lê Nhân Viên", "Nhân viên", manager.id());
    managerClient = fx.login(manager.email());
    directorClient = fx.login(director.email());
    staffClient = fx.login(staff.email());
    unpaidTypeId = fx.typeId(fx.admin, companyId, "Nghỉ không lương");
  }

  @AfterEach
  void tearDown() {
    fx.close();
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

    String requestId = fx.submitLeave(staffClient, companyId, unpaidTypeId).get("id").asString();
    int before = events.of(RequestStepOverdue.class).size();

    // 7 hours old -> below 8h threshold -> no reminder
    backdateStepOpenedAt(requestId, 1, 7);
    scheduler.scanDueReminders();
    assertThat(events.of(RequestStepOverdue.class)).hasSize(before);

    // 9 hours old -> past 8h threshold -> reminds delegated approver once
    backdateStepOpenedAt(requestId, 1, 9);
    scheduler.scanDueReminders();

    List<RequestStepOverdue> emitted = events.of(RequestStepOverdue.class);
    assertThat(emitted).hasSize(before + 1);
    RequestStepOverdue overdue = emitted.get(emitted.size() - 1);
    assertThat(overdue.requestId().toString()).isEqualTo(requestId);
    assertThat(overdue.stepPosition()).isEqualTo(1);
    assertThat(overdue.approverAccountIds()).containsExactly(UUID.fromString(director.accountId()));
    assertThat(overdue.hoursWaiting()).isGreaterThanOrEqualTo(9);

    // Second run must be idempotent (reminded_at already set)
    scheduler.scanDueReminders();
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

    String twoStepType = fx.createTwoStepType(companyId, manager.id(), director.id());
    String reqOverdueStep2 =
        fx.submitTextRequest(staffClient, companyId, twoStepType).get("id").asString();
    String reqApprovedEarly =
        fx.submitLeave(staffClient, companyId, unpaidTypeId).get("id").asString();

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
    scheduler.scanDueReminders();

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
    assertThat(fx.read(initial).get("approvalReminderHours").asInt()).isEqualTo(24);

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

    String otherCompany = fx.newCompany("RMO");
    ApiClient otherHr = fx.userWithRole(otherCompany, "HR");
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
}
