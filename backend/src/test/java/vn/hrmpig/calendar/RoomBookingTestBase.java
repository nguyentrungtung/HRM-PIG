package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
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

/**
 * Shared set-up for TASK-070 room booking tests: one company with HR, a manager, two staff (whose
 * direct manager is the manager) and a second company for leak checks. Times are on tomorrow
 * (Vietnam time) so they are always in the future and inside the 90-day window.
 */
abstract class RoomBookingTestBase extends IntegrationTestSupport {

  static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  static final AtomicLong SEQ = new AtomicLong(907_000_000_000L);

  @LocalServerPort int port;
  @Autowired AccountRepository accounts;
  @Autowired PasswordEncoder passwordEncoder;
  @Autowired JsonMapper json;
  @Autowired OrganizationFacade organization;

  @MockitoBean JavaMailSender mail;
  @MockitoBean VirusScannerPort scanner;
  @MockitoBean FileStoragePort storage;

  WorkflowNotificationFixture fx;
  String companyId;
  String otherCompanyId;
  Person hr;
  Person manager;
  Person staffA;
  Person staffB;
  ApiClient hrClient;
  ApiClient managerClient;
  ApiClient firstStaffClient;
  ApiClient secondStaffClient;
  ApiClient otherHrClient;
  LocalDate day;

  @BeforeEach
  void setUpCompany() {
    reset(mail, scanner, storage);
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    JdbcTemplate owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "room");
    companyId = fx.newCompany("ROOMA");
    otherCompanyId = fx.newCompany("ROOMB");
    String unit = fx.newUnit(companyId, "Phòng Hành chính");
    final String otherUnit = fx.newUnit(otherCompanyId, "Phòng B");
    hr = fx.newPerson(companyId, unit, "Nguyễn HR", "HR", true);
    manager = fx.newPerson(companyId, unit, "Phạm Quản Lý", "Quản lý", true);
    staffA = fx.newPerson(companyId, unit, "Trần Nhân Viên A", "Nhân viên", manager.id());
    staffB = fx.newPerson(companyId, unit, "Lê Nhân Viên B", "Nhân viên", manager.id());
    final Person otherHr = fx.newPerson(otherCompanyId, otherUnit, "HR Công ty B", "HR", true);
    hrClient = fx.login(hr.email());
    managerClient = fx.login(manager.email());
    firstStaffClient = fx.login(staffA.email());
    secondStaffClient = fx.login(staffB.email());
    otherHrClient = fx.login(otherHr.email());
    day = LocalDate.now(VN).plusDays(1);
  }

  @AfterEach
  void tearDownCompany() {
    fx.close();
  }

  Instant at(int hour, int minute) {
    return day.atTime(LocalTime.of(hour, minute)).atZone(VN).toInstant();
  }

  String createRoom(String name, boolean requiresApproval) {
    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/meeting-rooms",
            fx.write(room(name, requiresApproval)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  Map<String, Object> room(String name, boolean requiresApproval) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", name);
    body.put("capacity", 8);
    body.put("equipment", "Máy chiếu, bảng trắng");
    body.put("location", "Tầng 3");
    body.put("requiresApproval", requiresApproval);
    body.put("active", true);
    return body;
  }

  HttpResponse<String> book(
      ApiClient client, String roomId, Instant start, Instant end, List<String> attendees) {
    return client.post(
        "/api/v1/companies/" + companyId + "/room-bookings",
        fx.write(booking(roomId, "Họp dự án", start, end, attendees, null)));
  }

  Map<String, Object> booking(
      String roomId,
      String title,
      Instant start,
      Instant end,
      List<String> attendees,
      Long version) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("roomId", roomId);
    body.put("title", title);
    body.put("startAt", start.toString());
    body.put("endAt", end.toString());
    body.put("attendeeEmployeeIds", attendees);
    if (version != null) {
      body.put("version", version);
    }
    return body;
  }

  JsonNode meetingsOn(ApiClient client) {
    HttpResponse<String> feed =
        client.get(
            "/api/v1/companies/"
                + companyId
                + "/calendar/events?from="
                + day
                + "&to="
                + day
                + "&layers=MEETING");
    assertThat(feed.statusCode()).as(feed.body()).isEqualTo(200);
    return fx.read(feed);
  }

  JsonNode notificationsOf(ApiClient client) {
    return fx.read(client.get("/api/v1/companies/" + companyId + "/notifications")).get("content");
  }
}
