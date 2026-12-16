package vn.hrmpig.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.modulith.events.FailedEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-17 (TASK-030): internal announcements, subtree recipients, read tracking, and attachments. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AnnouncementIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(994_000_000_000L);
  private static final String PASSWORD = "announcement-test-password"; // kit:allow-secret
  private static final byte[] PDF_BYTES = "%PDF-1.4 announcement".getBytes(StandardCharsets.UTF_8);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private FailedEventPublications failed;
  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private UUID groupId;
  private final List<ApiClient> clients = new ArrayList<>();
  private final Map<String, byte[]> fakeBucket = new ConcurrentHashMap<>();

  private ApiClient admin;
  private String companyId;
  private String hrUnitId;
  private String techUnitId;
  private String backendUnitId;
  private String accountingUnitId;

  private Person hr;
  private Person techLead;
  private Person backendDev;
  private Person accountant;
  private Person resignedDev;

  private ApiClient hrClient;
  private ApiClient techLeadClient;
  private ApiClient backendDevClient;
  private ApiClient accountantClient;

  @BeforeEach
  void setUp() {
    reset(mail, scanner, storage);
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(scanner).scan(anyString(), any());
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    doNothing().when(storage).delete(anyString(), anyString());
    doAnswer(
            inv -> {
              fakeBucket.put(inv.getArgument(1), ((InputStream) inv.getArgument(3)).readAllBytes());
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any(), anyLong());
    when(storage.get(anyString(), anyString()))
        .thenAnswer(inv -> fakeBucket.get(inv.getArgument(1)));
    when(storage.open(anyString(), anyString()))
        .thenAnswer(inv ->
            new ByteArrayInputStream(fakeBucket.getOrDefault(inv.getArgument(1), new byte[0])));

    groupId = organization.groupId();
    admin = login(newAccount(true));
    companyId = newCompany("AN");
    hrUnitId = newUnit(companyId, "Phòng Nhân sự", null);
    techUnitId = newUnit(companyId, "Khối Kỹ thuật", null);
    backendUnitId = newUnit(companyId, "Team Backend", techUnitId);
    accountingUnitId = newUnit(companyId, "Phòng Kế toán", null);

    hr = newPerson(companyId, hrUnitId, "Nguyễn HR", "HR", true);
    techLead = newPerson(companyId, techUnitId, "Trần Trưởng Khối", "Nhân viên", true);
    backendDev = newPerson(companyId, backendUnitId, "Lê Lập Trình", "Nhân viên", true);
    accountant = newPerson(companyId, accountingUnitId, "Phạm Kế Toán", "Nhân viên", true);
    resignedDev = newPerson(companyId, backendUnitId, "Vũ Đã Nghỉ", "Nhân viên", false);

    hrClient = login(hr.email());
    techLeadClient = login(techLead.email());
    backendDevClient = login(backendDev.email());
    accountantClient = login(accountant.email());
  }

  @AfterEach
  void tearDown() {
    for (ApiClient c : clients) {
      c.close();
    }
    clients.clear();
  }

  @Test
  void unitSubtreeAnnouncementDeliversTracksReadAndStreamsAttachments() {
    clearInvocations(mail);
    HttpResponse<String> uploaded =
        hrClient.postMultipart(
            "/api/v1/companies/" + companyId + "/announcements/attachments",
            "file",
            "quyet-dinh.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
    String attachmentId = read(uploaded).get("attachmentId").asString();
    assertThat(read(uploaded).get("sizeBytes").asLong()).isEqualTo(PDF_BYTES.length);

    HttpResponse<String> published =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/announcements",
            write(
                Map.of(
                    "title",
                    "Lịch bảo trì hệ thống",
                    "content",
                    "<p>Chào <strong>anh em</strong></p><script>alert(1)</script>",
                    "targetType",
                    "UNIT",
                    "targetUnitId",
                    techUnitId,
                    "attachmentIds",
                    List.of(attachmentId))));
    assertThat(published.statusCode()).as(published.body()).isEqualTo(201);
    JsonNode pub = read(published);
    String annId = pub.get("id").asString();
    assertThat(pub.get("targetType").asString()).isEqualTo("UNIT");
    assertThat(pub.get("targetUnitName").asString()).isEqualTo("Khối Kỹ thuật");
    assertThat(pub.get("recipientCount").asInt()).isEqualTo(2);
    assertThat(pub.get("readCount").asInt()).isEqualTo(0);
    assertThat(pub.get("content").asString())
        .contains("<strong>anh em</strong>")
        .doesNotContain("<script>");
    assertThat(pub.get("attachments")).hasSize(1);

    // Target subtree users see it; accounting user outside subtree sees nothing and gets 403
    assertThat(
            read(techLeadClient.get("/api/v1/companies/" + companyId + "/announcements"))
                .get("content"))
        .hasSize(1);
    assertThat(
            read(backendDevClient.get("/api/v1/companies/" + companyId + "/announcements"))
                .get("content"))
        .hasSize(1);
    assertThat(
            read(accountantClient.get("/api/v1/companies/" + companyId + "/announcements"))
                .get("content"))
        .isEmpty();
    assertThat(accountantClient.get("/api/v1/announcements/" + annId).statusCode()).isEqualTo(403);
    assertThat(
            accountantClient
                .get("/api/v1/announcements/" + annId + "/attachments/" + attachmentId)
                .statusCode())
        .isEqualTo(403);

    // Recipient opens detail -> marks read; HR sees readCount incremented; recipient downloads file
    HttpResponse<String> techDetail = techLeadClient.get("/api/v1/announcements/" + annId);
    assertThat(techDetail.statusCode()).as(techDetail.body()).isEqualTo(200);
    assertThat(read(techDetail).get("readAt").isNull()).isFalse();

    JsonNode hrList = read(hrClient.get("/api/v1/companies/" + companyId + "/announcements"));
    assertThat(hrList.get("content").get(0).get("readCount").asInt()).isEqualTo(1);

    HttpResponse<byte[]> download =
        backendDevClient.getBytes(
            "/api/v1/announcements/" + annId + "/attachments/" + attachmentId);
    assertThat(download.statusCode()).isEqualTo(200);
    assertThat(download.body()).isEqualTo(PDF_BYTES);
    assertThat(download.headers().firstValue("Content-Type")).hasValue("application/pdf");

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          ArgumentCaptor<SimpleMailMessage> cap = ArgumentCaptor.forClass(SimpleMailMessage.class);
          verify(mail, atLeastOnce()).send(cap.capture());
          List<String> recipients =
              cap.getAllValues().stream()
                  .flatMap(m ->
                      m.getTo() == null
                          ? java.util.stream.Stream.empty()
                          : List.of(m.getTo()).stream())
                  .toList();
          assertThat(recipients).contains(techLead.email(), backendDev.email());
          assertThat(recipients).doesNotContain(accountant.email(), resignedDev.email());
        });
  }

  @Test
  void companyWideAnnouncementSurvivesSmtpFailureAndRetriesOutbox() {
    clearInvocations(mail);
    doThrow(new MailSendException("SMTP down")).when(mail).send(any(SimpleMailMessage.class));

    HttpResponse<String> published =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/announcements",
            write(
                Map.of(
                    "title",
                    "Thông báo toàn công ty",
                    "content",
                    "<p>Nghỉ lễ theo quy định</p>",
                    "targetType",
                    "COMPANY")));
    assertThat(published.statusCode()).as(published.body()).isEqualTo(201);
    JsonNode pub = read(published);
    // 4 active working employees with accounts: hr, techLead, backendDev, accountant
    assertThat(pub.get("recipientCount").asInt()).isEqualTo(4);

    // AC2: immediately visible in notification bell and announcement list despite SMTP outage
    JsonNode bell = read(accountantClient.get("/api/v1/companies/" + companyId + "/notifications"));
    assertThat(bell.get("content")).hasSize(1);
    assertThat(bell.get("content").get(0).get("kind").asString()).isEqualTo("ANNOUNCEMENT");
    assertThat(
            read(accountantClient.get("/api/v1/companies/" + companyId + "/announcements"))
                .get("content"))
        .hasSize(1);

    clearInvocations(mail);
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    failed.resubmit(ResubmissionOptions.defaults().withMinAge(Duration.ZERO));

    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          ArgumentCaptor<SimpleMailMessage> cap = ArgumentCaptor.forClass(SimpleMailMessage.class);
          verify(mail, atLeastOnce()).send(cap.capture());
          List<String> recipients =
              cap.getAllValues().stream()
                  .flatMap(m ->
                      m.getTo() == null
                          ? java.util.stream.Stream.empty()
                          : List.of(m.getTo()).stream())
                  .toList();
          assertThat(recipients)
              .contains(hr.email(), techLead.email(), backendDev.email(), accountant.email())
              .doesNotContain(resignedDev.email());
        });
  }

  @Test
  void validatesPermissionsInputsAttachmentsAndTenantIsolation() {
    // Non-creator cannot upload or publish
    assertThat(
            accountantClient
                .postMultipart(
                    "/api/v1/companies/" + companyId + "/announcements/attachments",
                    "file",
                    "a.pdf",
                    "application/pdf",
                    PDF_BYTES)
                .statusCode())
        .isEqualTo(403);
    assertThat(
            accountantClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title", "Blocked",
                            "content", "<p>hi</p>",
                            "targetType", "COMPANY")))
                .statusCode())
        .isEqualTo(403);

    // Unsupported binary file type rejected
    assertThat(
            hrClient
                .postMultipart(
                    "/api/v1/companies/" + companyId + "/announcements/attachments",
                    "file",
                    "evil.exe",
                    "application/octet-stream",
                    new byte[] {0x4d, 0x5a, 0x00, 0x01})
                .statusCode())
        .isEqualTo(400);

    // > 5 attachments rejected
    List<String> sixIds =
        List.of(
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString(),
            UUID.randomUUID().toString());
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "Too many files",
                            "content",
                            "<p>Body</p>",
                            "targetType",
                            "COMPANY",
                            "attachmentIds",
                            sixIds)))
                .statusCode())
        .isIn(400, 422);

    // Pure XSS script content rejected once sanitized to empty
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "XSS only",
                            "content",
                            "<script>alert(1)</script>",
                            "targetType",
                            "COMPANY")))
                .statusCode())
        .isEqualTo(422);

    // Cross-company unit rejected and cross-tenant announcement returns 404
    String otherCompanyId = newCompany("AO");
    String otherUnitId = newUnit(otherCompanyId, "Phòng Khác", null);
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "Wrong unit",
                            "content",
                            "<p>hi</p>",
                            "targetType",
                            "UNIT",
                            "targetUnitId",
                            otherUnitId)))
                .statusCode())
        .isEqualTo(422);

    String annId =
        read(hrClient.post(
                "/api/v1/companies/" + companyId + "/announcements",
                write(
                    Map.of(
                        "title", "Nội bộ A",
                        "content", "<p>Nội dung</p>",
                        "targetType", "COMPANY"))))
            .get("id")
            .asString();
    ApiClient otherHr =
        login(newPerson(otherCompanyId, otherUnitId, "HR Khác", "HR", true).email());
    assertThat(otherHr.get("/api/v1/announcements/" + annId).statusCode()).isEqualTo(404);
    assertThat(otherHr.get("/api/v1/companies/" + companyId + "/announcements").statusCode())
        .isEqualTo(404);

    // BLOCKER 1: Attachment from another module ("advance") cannot be linked into an announcement
    org.springframework.jdbc.core.JdbcTemplate owner =
        new org.springframework.jdbc.core.JdbcTemplate(
            new org.springframework.jdbc.datasource.DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    UUID foreignAttachmentId = UUID.randomUUID();
    owner.update(
        "insert into doc_attachment (id, group_id, company_id, owner_module, storage_bucket,"
            + " storage_key, original_name, content_type, size_bytes, uploaded_by, uploaded_at,"
            + " created_at, updated_at, version)"
            + " values (?, ?, ?::uuid, 'advance', 'test-bucket', 'k', 'receipt.pdf',"
            + " 'application/pdf', 100, ?::uuid, now(), now(), now(), 0)",
        foreignAttachmentId,
        groupId,
        companyId,
        UUID.randomUUID().toString());
    assertThat(
            hrClient
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "IDOR file",
                            "content",
                            "<p>Body</p>",
                            "targetType",
                            "COMPANY",
                            "attachmentIds",
                            List.of(foreignAttachmentId.toString()))))
                .statusCode())
        .isEqualTo(422);

    // TC-18: UNIT-scoped ANNOUNCEMENTS:CREATE role (scope=UNIT on techUnitId)
    String unitRoleId = createUnitScopedCreateRole(companyId);
    ApiClient unitHr =
        login(newPersonWithRoleId(companyId, techUnitId, "HR Kỹ Thuật", unitRoleId).email());
    assertThat(
            unitHr
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title", "No global", "content", "<p>x</p>", "targetType", "COMPANY")))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            unitHr
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "No sibling",
                            "content",
                            "<p>x</p>",
                            "targetType",
                            "UNIT",
                            "targetUnitId",
                            accountingUnitId)))
                .statusCode())
        .isEqualTo(403);
    assertThat(
            unitHr
                .post(
                    "/api/v1/companies/" + companyId + "/announcements",
                    write(
                        Map.of(
                            "title",
                            "Tech only",
                            "content",
                            "<p>x</p>",
                            "targetType",
                            "UNIT",
                            "targetUnitId",
                            backendUnitId)))
                .statusCode())
        .isEqualTo(201);
  }

  private String createUnitScopedCreateRole(String compId) {
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies/" + compId + "/roles",
            write(
                Map.of(
                    "name",
                    "UnitAnnCreator" + SEQ.incrementAndGet(),
                    "scope",
                    "UNIT",
                    "viewSensitive",
                    false,
                    "permissions",
                    List.of(Map.of("feature", "ANNOUNCEMENTS", "action", "CREATE")))));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private Person newPersonWithRoleId(String compId, String unit, String fullName, String roleId) {
    long n = SEQ.incrementAndGet();
    String email = "ann-unit-" + n + "@hrm.test";
    Account account =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    org.springframework.jdbc.core.JdbcTemplate owner =
        new org.springframework.jdbc.core.JdbcTemplate(
            new org.springframework.jdbc.datasource.DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, ?::uuid, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        compId,
        account.getId().toString(),
        roleId,
        unit);
    Map<String, Object> empBody = new LinkedHashMap<>();
    empBody.put("companyId", compId);
    empBody.put("unitId", unit);
    empBody.put("fullName", fullName);
    empBody.put("dateOfBirth", "1991-04-01");
    empBody.put("gender", "MALE");
    empBody.put("nationalId", String.format("%012d", n));
    empBody.put("phone", "0912345678");
    empBody.put("email", email);
    empBody.put("hireDate", "2024-01-01");
    empBody.put("jobTitle", "HR");
    HttpResponse<String> created = admin.post("/api/v1/employees", write(empBody));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return new Person(read(created).get("id").asString(), email);
  }

  private record Person(String employeeId, String email) {}

  private String newAccount(boolean sysAdmin) {
    long n = SEQ.incrementAndGet();
    String email = "ann-" + n + "@hrm.test";
    Account account = new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    if (sysAdmin) {
      account.grantSystemAdmin();
    }
    accounts.saveAndFlush(account);
    return email;
  }

  private String newCompany(String prefix) {
    long n = SEQ.incrementAndGet();
    String code = prefix + (n % 100_000L);
    HttpResponse<String> created =
        admin.post(
            "/api/v1/companies",
            write(
                Map.of(
                    "code", code,
                    "name", "Công ty " + code,
                    "employeeCodePrefix", code)));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private String newUnit(String compId, String name, String parentId) {
    long n = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "U" + (n % 1_000_000L));
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    HttpResponse<String> created =
        admin.post("/api/v1/companies/" + compId + "/units", write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return read(created).get("id").asString();
  }

  private Person newPerson(
      String compId, String unit, String fullName, String role, boolean working) {
    long n = SEQ.incrementAndGet();
    String email = "ann-emp-" + n + "@hrm.test";
    Account account =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    org.springframework.jdbc.core.JdbcTemplate owner =
        new org.springframework.jdbc.core.JdbcTemplate(
            new org.springframework.jdbc.datasource.DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) values (?::uuid, ?, ?::uuid, ?::uuid,"
            + " ?::uuid, null, now(), now(), 0)",
        UUID.randomUUID().toString(),
        groupId,
        compId,
        account.getId().toString(),
        findRoleId(compId, role));
    Map<String, Object> empBody = new LinkedHashMap<>();
    empBody.put("companyId", compId);
    empBody.put("unitId", unit);
    empBody.put("fullName", fullName);
    empBody.put("dateOfBirth", "1991-04-01");
    empBody.put("gender", "MALE");
    empBody.put("nationalId", String.format("%012d", n));
    empBody.put("phone", "0912345678");
    empBody.put("email", email);
    empBody.put("hireDate", "2024-01-01");
    empBody.put("jobTitle", role);
    HttpResponse<String> created = admin.post("/api/v1/employees", write(empBody));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String empId = read(created).get("id").asString();
    if (!working) {
      assertThat(
              admin
                  .put(
                      "/api/v1/employees/" + empId + "/leaving",
                      write(Map.of("lastDay", "2024-06-01", "reason", "Resigned")))
                  .statusCode())
          .isEqualTo(204);
    }
    return new Person(empId, email);
  }

  private String findRoleId(String compId, String name) {
    JsonNode roles = read(admin.get("/api/v1/companies/" + compId + "/roles"));
    for (JsonNode r : roles) {
      if (name.equals(r.get("name").asString())) {
        return r.get("id").asString();
      }
    }
    throw new IllegalStateException("Role not found: " + name);
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private JsonNode read(HttpResponse<String> res) {
    return json.readTree(res.body());
  }

  private String write(Object body) {
    return json.writeValueAsString(body);
  }
}
