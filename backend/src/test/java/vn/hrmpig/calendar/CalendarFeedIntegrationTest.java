package vn.hrmpig.calendar;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.time.LocalDate;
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
 * US-45 / BR-36 / FR-55 (TASK-069): auto-generated calendar events (approved leaves, holidays,
 * colleague birthdays without birth year, and HR-only contract & document expiries).
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class CalendarFeedIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(903_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private JdbcTemplate owner;
  private WorkflowNotificationFixture fx;
  private String companyId;
  private String otherCompanyId;
  private String salesUnitId;
  private String techUnitId;

  private Person hr;
  private Person manager;
  private Person empA;
  private Person empB;
  private Person otherCompanyEmp;

  private ApiClient hrClient;
  private ApiClient managerClient;
  private ApiClient aliceClient;
  private ApiClient bobClient;

  @BeforeEach
  void setUp() {
    reset(mail, scanner, storage);
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));

    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "calfeed");
    companyId = fx.newCompany("CFDA");
    otherCompanyId = fx.newCompany("CFDB");
    salesUnitId = fx.newUnit(companyId, "Phòng Kinh doanh", null);
    techUnitId = fx.newUnit(companyId, "Phòng Kỹ thuật", null);

    hr = fx.newPerson(companyId, salesUnitId, "Nguyễn HR", "HR", true);
    manager = fx.newPerson(companyId, salesUnitId, "Trần Quản Lý", "Quản lý", true);
    empA = fx.newPerson(companyId, salesUnitId, "Phạm Văn A", "Nhân viên", manager.id());
    empB = fx.newPerson(companyId, techUnitId, "Lê Thị B", "Nhân viên", true);
    String otherUnitId = fx.newUnit(otherCompanyId, "Khối B", null);
    otherCompanyEmp = fx.newPerson(otherCompanyId, otherUnitId, "Người Ngoài", "Nhân viên", true);

    hrClient = fx.login(hr.email());
    managerClient = fx.login(manager.email());
    aliceClient = fx.login(empA.email());
    bobClient = fx.login(empB.email());
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void showsApprovedLeaveToOwnerAndManagerOnly() {
    String leaveTypeId = fx.typeId(aliceClient, companyId, "Nghỉ phép năm");
    String periodId = fx.fieldId(fx.admin, leaveTypeId, "Từ ngày – đến ngày");
    String daysId = fx.fieldId(fx.admin, leaveTypeId, "Số ngày nghỉ");
    String reasonId = fx.fieldId(fx.admin, leaveTypeId, "Lý do");

    HttpResponse<String> submitted =
        aliceClient.post(
            "/api/v1/companies/" + companyId + "/requests",
            fx.write(
                Map.of(
                    "requestTypeId",
                    leaveTypeId,
                    "values",
                    Map.of(periodId, "2026-03-10/2026-03-11", daysId, "2", reasonId, "Việc nhà"))));
    assertThat(submitted.statusCode()).as(submitted.body()).isEqualTo(201);
    String requestId = fx.read(submitted).get("id").asString();
    assertThat(
            managerClient
                .post("/api/v1/requests/" + requestId + "/approve", "{\"note\":\"OK\"}")
                .statusCode())
        .isEqualTo(200);

    // Owner sees approved leave covering 10-11/03
    JsonNode aliceFeed =
        fx.read(
            aliceClient.get(
                "/api/v1/companies/"
                    + companyId
                    + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=LEAVE"));
    assertThat(aliceFeed).hasSize(1);
    assertThat(aliceFeed.get(0).get("title").asString()).contains("Nghỉ phép");
    assertThat(aliceFeed.get(0).get("startAt").asString()).isEqualTo("2026-03-09T17:00:00Z");
    assertThat(aliceFeed.get(0).get("endAt").asString()).startsWith("2026-03-11T16:59:59");
    assertThat(aliceFeed.get(0).get("editable").asBoolean()).isFalse();

    // Manager sees subordinate's leave
    assertThat(
            fx.read(
                managerClient.get(
                    "/api/v1/companies/"
                        + companyId
                        + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=LEAVE")))
        .hasSize(1);

    // Peer in another unit does not see empA's leave
    assertThat(
            fx.read(
                bobClient.get(
                    "/api/v1/companies/"
                        + companyId
                        + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=LEAVE")))
        .isEmpty();
  }

  @Test
  void showsColleagueBirthdayMonthDayWithoutBirthYear() {
    owner.update(
        "update emp_employee set date_of_birth = ? where id = ?::uuid",
        LocalDate.of(1995, 3, 15),
        empA.id());
    owner.update(
        "update emp_employee set date_of_birth = ? where id = ?::uuid",
        LocalDate.of(1992, 3, 15),
        otherCompanyEmp.id());

    HttpResponse<String> response =
        bobClient.get(
            "/api/v1/companies/"
                + companyId
                + "/calendar/events?from=2026-03-01&to=2026-03-31&layers=BIRTHDAY");
    assertThat(response.statusCode()).isEqualTo(200);
    assertThat(response.body()).doesNotContain("1995").doesNotContain("1992");

    JsonNode items = fx.read(response);
    assertThat(items)
        .extracting(n -> n.get("title").asString())
        .contains("Sinh nhật Phạm Văn A")
        .doesNotContain("Sinh nhật Người Ngoài");
  }

  @Test
  void showsHolidaysToAllAndRestrictsContractAndDocumentExpiriesToHr() {
    // Holiday in attendance
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/holidays",
                    fx.write(
                        Map.of(
                            "holidayDate", "2026-03-20",
                            "name", "Ngày thành lập công ty",
                            "kind", "HOLIDAY")))
                .statusCode())
        .isEqualTo(201);

    // Expiring contract for empA
    assertThat(
            hrClient
                .post(
                    "/api/v1/employees/" + empA.id() + "/contracts",
                    fx.write(
                        Map.of(
                            "number", "HD-069",
                            "type", "FIXED_TERM",
                            "startDate", "2025-03-25",
                            "endDate", "2026-03-25")))
                .statusCode())
        .isEqualTo(201);

    // Expiring sensitive document for empA via default document type CCCD_SCAN
    JsonNode docTypes = fx.read(hrClient.get("/api/v1/document-types?companyId=" + companyId));
    String docTypeId = docTypes.get(0).get("id").asString();
    for (JsonNode dt : docTypes) {
      if (dt.get("sensitive").asBoolean()) {
        docTypeId = dt.get("id").asString();
        break;
      }
    }
    owner.update(
        "insert into doc_file (id, group_id, company_id, employee_id, doc_type_id,"
            + " storage_bucket, storage_key, original_name, content_type, size_bytes, expires_at,"
            + " uploaded_by, uploaded_at, created_at, updated_at, version) values (?, ?, ?::uuid,"
            + " ?::uuid, ?::uuid, 'test-bucket', 'k1', 'cccd-bi-mat.pdf', 'application/pdf',"
            + " 1024, ?, ?::uuid, now(), now(), now(), 0)",
        UUID.randomUUID(),
        organization.groupId(),
        companyId,
        empA.id(),
        docTypeId,
        LocalDate.of(2026, 3, 28),
        hr.accountId());

    // Employee sees HOLIDAY but NOT CONTRACT_EXPIRY or DOCUMENT_EXPIRY
    JsonNode empItems =
        fx.read(
            bobClient.get(
                "/api/v1/companies/"
                    + companyId
                    + "/calendar/events?from=2026-03-01&to=2026-03-31"
                    + "&layers=HOLIDAY,CONTRACT_EXPIRY,DOCUMENT_EXPIRY"));
    assertThat(empItems).extracting(n -> n.get("sourceType").asString()).containsOnly("HOLIDAY");

    // HR sees HOLIDAY, CONTRACT_EXPIRY, and DOCUMENT_EXPIRY
    JsonNode hrItems =
        fx.read(
            hrClient.get(
                "/api/v1/companies/"
                    + companyId
                    + "/calendar/events?from=2026-03-01&to=2026-03-31"
                    + "&layers=HOLIDAY,CONTRACT_EXPIRY,DOCUMENT_EXPIRY"));
    assertThat(hrItems)
        .extracting(n -> n.get("sourceType").asString())
        .containsExactlyInAnyOrder("HOLIDAY", "CONTRACT_EXPIRY", "DOCUMENT_EXPIRY");
  }
}
