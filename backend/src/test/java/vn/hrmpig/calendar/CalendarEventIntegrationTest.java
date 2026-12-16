package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;

/** US-44 & US-45 (TASK-069): company/personal calendar CRUD, recurrence, privacy, and BVA. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class CalendarEventIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(902_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private WorkflowNotificationFixture fx;
  private String companyId;
  private String otherCompanyId;
  private String warehouseUnitId;
  private String warehouseSubUnitId;
  private String accountingUnitId;
  private String otherUnitId;

  private Person hr;
  private Person warehouseStaff;
  private Person accountant;

  private ApiClient hrClient;
  private ApiClient warehouseClient;
  private ApiClient accountantClient;

  @BeforeEach
  void setUp() {
    reset(mail, scanner, storage);
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));

    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "calev");
    companyId = fx.newCompany("CEVA");
    otherCompanyId = fx.newCompany("CEVB");
    warehouseUnitId = fx.newUnit(companyId, "Phòng Kho", null);
    warehouseSubUnitId = fx.newUnit(companyId, "Tổ Giao nhận", warehouseUnitId);
    accountingUnitId = fx.newUnit(companyId, "Phòng Kế toán", null);
    otherUnitId = fx.newUnit(otherCompanyId, "Kho B", null);

    hr = fx.newPerson(companyId, accountingUnitId, "Nguyễn HR", "HR", true);
    warehouseStaff = fx.newPerson(companyId, warehouseSubUnitId, "Trần Thủ Kho", "Nhân viên", true);
    accountant = fx.newPerson(companyId, accountingUnitId, "Lê Kế Toán", "Nhân viên", true);

    hrClient = fx.login(hr.email());
    warehouseClient = fx.login(warehouseStaff.email());
    accountantClient = fx.login(accountant.email());
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void expandsWeeklyRecurringCompanyEventAcrossMonth() {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("scope", "COMPANY");
    body.put("title", "Giao ban");
    body.put("startAt", "2026-03-02T02:00:00Z"); // 09:00 Asia/Ho_Chi_Minh
    body.put("endAt", "2026-03-02T02:30:00Z");
    body.put("allDay", false);
    body.put("recurrenceRule", "WEEKLY");
    body.put("remindMinutesBefore", 15);
    body.put("audienceType", "COMPANY");

    HttpResponse<String> created =
        hrClient.post("/api/v1/companies/" + companyId + "/calendar/events", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

    HttpResponse<String> feed =
        warehouseClient.get(
            "/api/v1/companies/"
                + companyId
                + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=COMPANY_EVENT");
    assertThat(feed.statusCode()).isEqualTo(200);
    JsonNode items = fx.read(feed);
    assertThat(items).hasSize(5);
    assertThat(items)
        .extracting(n -> n.get("startAt").asString())
        .containsExactly(
            "2026-03-02T02:00:00Z",
            "2026-03-09T02:00:00Z",
            "2026-03-16T02:00:00Z",
            "2026-03-23T02:00:00Z",
            "2026-03-30T02:00:00Z");
  }

  @Test
  void rejectsCompanyEventMutationsWithoutCalendarManagePermissions() {
    Map<String, Object> companyBody =
        Map.of(
            "scope", "COMPANY",
            "title", "Họp toàn công ty",
            "startAt", "2026-03-15T07:00:00Z",
            "endAt", "2026-03-15T08:00:00Z",
            "audienceType", "COMPANY");

    HttpResponse<String> forbiddenCreate =
        warehouseClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events", fx.write(companyBody));
    assertThat(forbiddenCreate.statusCode()).isEqualTo(403);

    HttpResponse<String> createdByHr =
        hrClient.post("/api/v1/companies/" + companyId + "/calendar/events", fx.write(companyBody));
    assertThat(createdByHr.statusCode()).isEqualTo(201);
    String eventId = fx.read(createdByHr).get("id").asString();
    long version = fx.read(createdByHr).get("version").asLong();

    Map<String, Object> updateBody = new LinkedHashMap<>(companyBody);
    updateBody.put("version", version);
    assertThat(
            warehouseClient
                .put("/api/v1/calendar/events/" + eventId, fx.write(updateBody))
                .statusCode())
        .isEqualTo(403);
    assertThat(warehouseClient.delete("/api/v1/calendar/events/" + eventId).statusCode())
        .isEqualTo(403);
  }

  @Test
  void keepsPersonalEventsPrivateFromColleaguesHrAndAdmin() {
    Map<String, Object> personalBody =
        Map.of(
            "scope", "PERSONAL",
            "title", "Nộp báo cáo",
            "startAt", "2026-03-18T09:00:00Z", // 16:00 Asia/Ho_Chi_Minh
            "endAt", "2026-03-18T09:00:00Z",
            "remindMinutesBefore", 15);

    HttpResponse<String> created =
        warehouseClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events", fx.write(personalBody));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String personalId = fx.read(created).get("id").asString();

    // Owner sees it
    JsonNode ownFeed =
        fx.read(
            warehouseClient.get(
                "/api/v1/companies/"
                    + companyId
                    + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=PERSONAL_EVENT"));
    assertThat(ownFeed).hasSize(1);
    assertThat(ownFeed.get(0).get("title").asString()).isEqualTo("Nộp báo cáo");

    // Colleague, HR, and system admin cannot see it in feed or access directly
    for (ApiClient other : List.of(accountantClient, hrClient, fx.admin)) {
      JsonNode otherFeed =
          fx.read(
              other.get(
                  "/api/v1/companies/"
                      + companyId
                      + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=PERSONAL_EVENT"));
      assertThat(otherFeed).isEmpty();
      assertThat(other.get("/api/v1/calendar/events/" + personalId).statusCode()).isEqualTo(404);
      Map<String, Object> hijackUpdate = new LinkedHashMap<>(personalBody);
      hijackUpdate.put("version", 0L);
      assertThat(
              other
                  .put("/api/v1/calendar/events/" + personalId, fx.write(hijackUpdate))
                  .statusCode())
          .isEqualTo(404);
      assertThat(other.delete("/api/v1/calendar/events/" + personalId).statusCode()).isEqualTo(404);
    }

    // Owner updates and deletes successfully
    Map<String, Object> ownerUpdate = new LinkedHashMap<>(personalBody);
    ownerUpdate.put("title", "Nộp báo cáo tuần");
    ownerUpdate.put("version", 0L);
    HttpResponse<String> updated =
        warehouseClient.put("/api/v1/calendar/events/" + personalId, fx.write(ownerUpdate));
    assertThat(updated.statusCode()).isEqualTo(200);
    assertThat(fx.read(updated).get("title").asString()).isEqualTo("Nộp báo cáo tuần");
    assertThat(warehouseClient.delete("/api/v1/calendar/events/" + personalId).statusCode())
        .isEqualTo(204);
  }

  @Test
  void filtersTargetedCompanyEventToInvitedUnitSubtree() {
    Map<String, Object> targetedBody =
        Map.of(
            "scope", "COMPANY",
            "title", "Đào tạo PCCC",
            "startAt", "2026-03-15T07:00:00Z",
            "endAt", "2026-03-15T08:00:00Z",
            "audienceType", "TARGETED",
            "unitIds", List.of(warehouseUnitId));

    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events", fx.write(targetedBody));
    assertThat(created.statusCode()).isEqualTo(201);
    String eventId = fx.read(created).get("id").asString();

    assertThat(
            fx.read(
                warehouseClient.get(
                    "/api/v1/companies/"
                        + companyId
                        + "/calendar/events?from=2026-03-01&to=2026-03-31")))
        .hasSize(1);
    assertThat(warehouseClient.get("/api/v1/calendar/events/" + eventId).statusCode())
        .isEqualTo(200);

    // Accountant in another unit does not see targeted event for Warehouse
    assertThat(
            fx.read(
                accountantClient.get(
                    "/api/v1/companies/"
                        + companyId
                        + "/calendar/events?from=2026-03-01&to=2026-03-31")))
        .isEmpty();
    assertThat(accountantClient.get("/api/v1/calendar/events/" + eventId).statusCode())
        .isEqualTo(404);
  }

  @Test
  void rejectsInvalidInputsCrossCompanyTargetsAndStaleVersion() {
    // Unauthenticated
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(
              anon.get(
                      "/api/v1/companies/"
                          + companyId
                          + "/calendar/events?from=2026-03-01&to=2026-03-31")
                  .statusCode())
          .isEqualTo(401);
    }

    // Invalid time range endAt < startAt -> 400
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/calendar/events",
                    fx.write(
                        Map.of(
                            "scope", "COMPANY",
                            "title", "Lỗi giờ",
                            "startAt", "2026-03-15T08:00:00Z",
                            "endAt", "2026-03-15T07:00:00Z",
                            "audienceType", "COMPANY")))
                .statusCode())
        .isEqualTo(400);

    // Feed range > 93 days -> 400
    assertThat(
            hrClient
                .get(
                    "/api/v1/companies/"
                        + companyId
                        + "/calendar/events?from=2026-01-01&to=2026-04-10")
                .statusCode())
        .isEqualTo(400);

    // Targeted with empty invitees -> 422
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/calendar/events",
                    fx.write(
                        Map.of(
                            "scope", "COMPANY",
                            "title", "Thiếu người",
                            "startAt", "2026-03-15T07:00:00Z",
                            "endAt", "2026-03-15T08:00:00Z",
                            "audienceType", "TARGETED")))
                .statusCode())
        .isEqualTo(422);

    // Targeted unit from another company -> 422
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/calendar/events",
                    fx.write(
                        Map.of(
                            "scope", "COMPANY",
                            "title", "Đơn vị công ty khác",
                            "startAt", "2026-03-15T07:00:00Z",
                            "endAt", "2026-03-15T08:00:00Z",
                            "audienceType", "TARGETED",
                            "unitIds", List.of(otherUnitId))))
                .statusCode())
        .isEqualTo(422);

    // Optimistic lock 409 on stale version
    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/calendar/events",
            fx.write(
                Map.of(
                    "scope", "COMPANY",
                    "title", "V1",
                    "startAt", "2026-03-20T07:00:00Z",
                    "endAt", "2026-03-20T08:00:00Z",
                    "audienceType", "COMPANY")));
    String id = fx.read(created).get("id").asString();
    assertThat(
            hrClient
                .put(
                    "/api/v1/calendar/events/" + id,
                    fx.write(
                        Map.of(
                            "scope", "COMPANY",
                            "title", "V2",
                            "startAt", "2026-03-20T07:00:00Z",
                            "endAt", "2026-03-20T08:00:00Z",
                            "audienceType", "COMPANY",
                            "version", 0L)))
                .statusCode())
        .isEqualTo(200);
    assertThat(
            hrClient
                .put(
                    "/api/v1/calendar/events/" + id,
                    fx.write(
                        Map.of(
                            "scope", "COMPANY",
                            "title", "V3 stale",
                            "startAt", "2026-03-20T07:00:00Z",
                            "endAt", "2026-03-20T08:00:00Z",
                            "audienceType", "COMPANY",
                            "version", 0L)))
                .statusCode())
        .isEqualTo(409);
  }
}
