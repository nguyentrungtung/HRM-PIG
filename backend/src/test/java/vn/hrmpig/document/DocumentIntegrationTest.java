package vn.hrmpig.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.DocumentExpiryService;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-24 & US-25 (TASK-038): employee documents, sensitive hiding, audit, and expiry reminders. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
@RecordApplicationEvents
class DocumentIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "doc-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(900_000_000_000L);
  private static final byte[] PDF_BYTES =
      "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private DocumentExpiryService expiryService;
  @Autowired private ApplicationEvents events;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private final Map<String, byte[]> fakeBucket = new ConcurrentHashMap<>();
  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private JdbcTemplate owner;

  @BeforeEach
  void setUp() {
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("employee-docs");
    when(storage.presignedGetUrl(anyString(), anyString(), anyString(), anyString()))
        .thenReturn(Optional.empty());
    org.mockito.Mockito.doAnswer(
            inv -> {
              fakeBucket.put(
                  inv.getArgument(1), ((java.io.InputStream) inv.getArgument(3)).readAllBytes());
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any(), org.mockito.ArgumentMatchers.anyLong());
    when(storage.get(anyString(), anyString()))
        .thenAnswer(inv -> fakeBucket.getOrDefault(inv.getArgument(1), new byte[0]));
    when(storage.open(anyString(), anyString()))
        .thenAnswer(inv ->
            new java.io.ByteArrayInputStream(
                fakeBucket.getOrDefault(inv.getArgument(1), new byte[0])));
    doNothing().when(storage).delete(anyString(), anyString());
    doNothing().when(scanner).scan(anyString(), any());

    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    String adminEmail = "doc-admin-" + UUID.randomUUID() + "@hrm.local";
    Account account =
        new Account(adminEmail, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    account.grantSystemAdmin();
    accounts.save(account);
    admin = client().login(adminEmail, PASSWORD);
  }

  @AfterEach
  void tearDown() {
    for (ApiClient c : clients) {
      c.close();
    }
    clients.clear();
  }

  @Test
  void uploadAndPreviewPdf() throws Exception {
    UUID companyId = createCompany("DOC1");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID employeeId = createEmployee(companyId, unitId, "Nguyễn Văn A");

    JsonNode types =
        json.readTree(admin.get("/api/v1/document-types?companyId=" + companyId).body());
    UUID degreeTypeId = findTypeId(types, "DEGREE");

    HttpResponse<String> uploaded =
        admin.postMultipart(
            "/api/v1/employees/" + employeeId + "/documents?docTypeId=" + degreeTypeId,
            "file",
            "bang-dai-hoc.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(uploaded.statusCode()).isEqualTo(201);
    JsonNode created = json.readTree(uploaded.body());
    UUID docId = UUID.fromString(created.get("id").asText());
    assertThat(created.get("previewable").asBoolean()).isTrue();
    assertThat(created.get("originalName").asText()).isEqualTo("bang-dai-hoc.pdf");

    JsonNode listed =
        json.readTree(admin.get("/api/v1/employees/" + employeeId + "/documents").body());
    assertThat(listed.size()).isEqualTo(1);

    HttpResponse<String> downloadUrl = admin.get("/api/v1/documents/" + docId + "/download-url");
    assertThat(downloadUrl.statusCode()).isEqualTo(200);
    JsonNode urlJson = json.readTree(downloadUrl.body());
    assertThat(urlJson.get("url").asText()).isEqualTo("/api/v1/documents/" + docId + "/content");
    assertThat(urlJson.get("previewable").asBoolean()).isTrue();

    HttpResponse<String> content = admin.get("/api/v1/documents/" + docId + "/content");
    assertThat(content.statusCode()).isEqualTo(200);
    assertThat(content.body()).startsWith("%PDF-1.7");

    assertThat(admin.delete("/api/v1/documents/" + docId).statusCode()).isEqualTo(204);
    assertThat(json.readTree(admin.get("/api/v1/employees/" + employeeId + "/documents").body()))
        .isEmpty();
  }

  @Test
  void hidesSensitiveDocumentWithoutPermissionAndAuditsWhenAllowed() throws Exception {
    UUID companyId = createCompany("DOC2");
    UUID unitId = createUnit(companyId, "Phòng Kinh doanh");
    UUID employeeId = createEmployee(companyId, unitId, "Trần Thị B");

    JsonNode types =
        json.readTree(admin.get("/api/v1/document-types?companyId=" + companyId).body());
    UUID cccdTypeId = findTypeId(types, "CCCD_SCAN");

    HttpResponse<String> uploaded =
        admin.postMultipart(
            "/api/v1/employees/"
                + employeeId
                + "/documents?docTypeId="
                + cccdTypeId
                + "&expiresAt=2028-12-31",
            "file",
            "cccd-mat-truoc.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(uploaded.statusCode()).isEqualTo(201);
    UUID docId = UUID.fromString(json.readTree(uploaded.body()).get("id").asText());

    ApiClient managerNoSensitive =
        createUserWithRole(companyId, unitId, "UNIT", false, List.of("DOCUMENTS:VIEW"));
    JsonNode managerList =
        json.readTree(
            managerNoSensitive.get("/api/v1/employees/" + employeeId + "/documents").body());
    assertThat(managerList.size()).isEqualTo(1);
    assertThat(managerList.get(0).get("sensitive").asBoolean()).isTrue();
    assertThat(managerList.get(0).get("canAccess").asBoolean()).isFalse();

    HttpResponse<String> forbidden =
        managerNoSensitive.get("/api/v1/documents/" + docId + "/download-url");
    assertThat(forbidden.statusCode()).isEqualTo(403);
    assertThat(forbidden.body()).contains("DOC_SENSITIVE_FORBIDDEN");

    // TC-08: HR with SENSITIVE:VIEW can download and creates an audit record
    ApiClient hrWithSensitive =
        createUserWithRole(companyId, unitId, "COMPANY", true, List.of("DOCUMENTS:VIEW"));
    assertThat(hrWithSensitive.get("/api/v1/documents/" + docId + "/download-url").statusCode())
        .isEqualTo(200);
    Integer auditCount =
        owner.queryForObject(
            "select count(*) from audit_log where entity_type = 'DOCUMENT' and entity_id = ? and"
                + " action = 'VIEW_SENSITIVE'",
            Integer.class,
            docId);
    assertThat(auditCount).isEqualTo(1);
  }

  @Test
  void marksExpiringSoonAndNotifiesHrAndIgnoresWithoutExpiry() throws Exception {
    UUID companyId = createCompany("DOC3");
    UUID unitId = createUnit(companyId, "Phòng Vận hành");
    UUID employeeId = createEmployee(companyId, unitId, "Lê Văn C");
    createUserWithRole(companyId, unitId, "COMPANY", false, List.of("DOCUMENTS:VIEW"));

    JsonNode types =
        json.readTree(admin.get("/api/v1/document-types?companyId=" + companyId).body());
    UUID certTypeId = findTypeId(types, "CERTIFICATE");
    UUID degreeTypeId = findTypeId(types, "DEGREE");

    LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    LocalDate in20Days = today.plusDays(20);
    HttpResponse<String> expiringUpload =
        admin.postMultipart(
            "/api/v1/employees/"
                + employeeId
                + "/documents?docTypeId="
                + certTypeId
                + "&expiresAt="
                + in20Days,
            "file",
            "chung-chi-an-toan.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(expiringUpload.statusCode()).isEqualTo(201);
    JsonNode expiringCreated = json.readTree(expiringUpload.body());
    assertThat(expiringCreated.get("expiryStatus").asText()).isEqualTo("EXPIRING_SOON");

    // TC-05: document without expiresAt must never trigger reminders
    HttpResponse<String> noExpiryUpload =
        admin.postMultipart(
            "/api/v1/employees/" + employeeId + "/documents?docTypeId=" + degreeTypeId,
            "file",
            "bang-cu-nhan.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(noExpiryUpload.statusCode()).isEqualTo(201);

    JsonNode expiringList =
        json.readTree(
            admin.get("/api/v1/documents/expiring?companyId=" + companyId + "&days=30").body());
    assertThat(expiringList.size()).isEqualTo(1);
    assertThat(expiringList.get(0).get("expiryStatus").asText()).isEqualTo("EXPIRING_SOON");

    int notified = expiryService.scanExpiringDocuments(today);
    assertThat(notified).isEqualTo(1);
    assertThat(events.stream(DocumentExpiring.class).count()).isEqualTo(1);
    verify(mail, times(1)).send(any(SimpleMailMessage.class));

    // Re-running on the same day is idempotent (no duplicate email)
    assertThat(expiryService.scanExpiringDocuments(today)).isZero();
    verify(mail, times(1)).send(any(SimpleMailMessage.class));
  }

  @Test
  void ignoresDocumentsWithoutExpiry() throws Exception {
    UUID companyId = createCompany("DOC4");
    UUID unitId = createUnit(companyId, "Phòng Nhân sự");
    UUID employeeId = createEmployee(companyId, unitId, "Phạm Văn D");
    JsonNode types =
        json.readTree(admin.get("/api/v1/document-types?companyId=" + companyId).body());
    UUID degreeTypeId = findTypeId(types, "DEGREE");

    assertThat(
            admin
                .postMultipart(
                    "/api/v1/employees/" + employeeId + "/documents?docTypeId=" + degreeTypeId,
                    "file",
                    "bang-thac-si.pdf",
                    "application/pdf",
                    PDF_BYTES)
                .statusCode())
        .isEqualTo(201);

    assertThat(expiryService.scanExpiringDocuments(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"))))
        .isZero();
    verifyNoInteractions(mail);
  }

  @Test
  void enforcesCrossCompanyAndUnitScopeIsolationAndErrorPaths() throws Exception {
    UUID companyA = createCompany("ISOA");
    UUID companyB = createCompany("ISOB");
    UUID unitA1 = createUnit(companyA, "Đơn vị A1");
    UUID unitA2 = createUnit(companyA, "Đơn vị A2");
    UUID unitB1 = createUnit(companyB, "Đơn vị B1");

    UUID empA2 = createEmployee(companyA, unitA2, "Nhân viên A2");
    UUID empB1 = createEmployee(companyB, unitB1, "Nhân viên B1");

    JsonNode typesA =
        json.readTree(admin.get("/api/v1/document-types?companyId=" + companyA).body());
    UUID degreeA = findTypeId(typesA, "DEGREE");
    UUID certA = findTypeId(typesA, "CERTIFICATE");

    // Unit A1 manager cannot view Unit A2 employee documents (403)
    ApiClient unitA1Manager =
        createUserWithRole(companyA, unitA1, "UNIT", false, List.of("DOCUMENTS:VIEW"));
    assertThat(unitA1Manager.get("/api/v1/employees/" + empA2 + "/documents").statusCode())
        .isEqualTo(403);

    // Company A HR cannot list Company B employee documents or types (403/404)
    ApiClient hrA =
        createUserWithRole(
            companyA,
            unitA1,
            "COMPANY",
            true,
            List.of("DOCUMENTS:VIEW", "DOCUMENTS:CREATE", "DOCUMENTS:UPDATE", "DOCUMENTS:DELETE"));
    assertThat(hrA.get("/api/v1/employees/" + empB1 + "/documents").statusCode()).isIn(403, 404);
    assertThat(hrA.get("/api/v1/document-types?companyId=" + companyB).statusCode()).isEqualTo(403);

    // Spoofed extension rejected (400 DOC_UNSUPPORTED_TYPE)
    HttpResponse<String> spoofed =
        hrA.postMultipart(
            "/api/v1/employees/" + empA2 + "/documents?docTypeId=" + degreeA,
            "file",
            "fake.pdf",
            "application/pdf",
            "MZ-not-a-pdf".getBytes(StandardCharsets.US_ASCII));
    assertThat(spoofed.statusCode()).isEqualTo(400);
    assertThat(spoofed.body()).contains("DOC_UNSUPPORTED_TYPE");

    // Expiry required for CERTIFICATE (400 DOC_EXPIRY_REQUIRED)
    HttpResponse<String> missingExpiry =
        hrA.postMultipart(
            "/api/v1/employees/" + empA2 + "/documents?docTypeId=" + certA,
            "file",
            "cert.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(missingExpiry.statusCode()).isEqualTo(400);
    assertThat(missingExpiry.body()).contains("DOC_EXPIRY_REQUIRED");

    // DocumentType CRUD + DOC_TYPE_IN_USE (409)
    HttpResponse<String> createdType =
        hrA.post(
            "/api/v1/document-types?companyId=" + companyA,
            "{\"code\":\"CUSTOM_DOC\",\"name\":\"Tài liệu"
                + " riêng\",\"sensitive\":false,\"requiresExpiry\":false}");
    assertThat(createdType.statusCode()).isEqualTo(201);
    UUID customTypeId = UUID.fromString(json.readTree(createdType.body()).get("id").asText());

    assertThat(
            hrA.postMultipart(
                    "/api/v1/employees/" + empA2 + "/documents?docTypeId=" + customTypeId,
                    "file",
                    "custom.pdf",
                    "application/pdf",
                    PDF_BYTES)
                .statusCode())
        .isEqualTo(201);
    HttpResponse<String> deleteInUse = hrA.delete("/api/v1/document-types/" + customTypeId);
    assertThat(deleteInUse.statusCode()).isEqualTo(409);
    assertThat(deleteInUse.body()).contains("DOC_TYPE_IN_USE");
  }

  private static UUID findTypeId(JsonNode types, String code) {
    for (JsonNode n : types) {
      if (code.equals(n.get("code").asText())) {
        return UUID.fromString(n.get("id").asText());
      }
    }
    throw new IllegalStateException("Missing document type " + code);
  }

  private ApiClient createUserWithRole(
      UUID companyId, UUID unitId, String scope, boolean viewSensitive, List<String> permissions)
      throws Exception {
    UUID roleId = UUID.randomUUID();
    UUID groupId = organization.groupId();
    owner.update(
        "insert into iam_role (id, group_id, company_id, name, scope, view_sensitive, created_at,"
            + " updated_at, version) values (?, ?, ?, ?, ?, ?, ?, ?, 0)",
        roleId,
        groupId,
        companyId,
        "Role-" + roleId,
        scope,
        viewSensitive,
        java.sql.Timestamp.from(Instant.now()),
        java.sql.Timestamp.from(Instant.now()));
    for (String perm : permissions) {
      String[] parts = perm.split(":");
      owner.update(
          "insert into iam_role_permission (role_id, feature, action) values (?, ?, ?)",
          roleId,
          parts[0],
          parts[1]);
    }
    String email = "doc-user-" + UUID.randomUUID() + "@hrm.local";
    Account acc =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id, unit_id,"
            + " created_at, updated_at, version) values (?, ?, ?, ?, ?, ?, ?, ?, 0)",
        UUID.randomUUID(),
        groupId,
        companyId,
        acc.getId(),
        roleId,
        "UNIT".equals(scope) ? unitId : null,
        java.sql.Timestamp.from(Instant.now()),
        java.sql.Timestamp.from(Instant.now()));
    return client().login(email, PASSWORD);
  }

  private UUID createCompany(String prefix) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", prefix + "-" + SEQ.incrementAndGet());
    body.put("name", "Công ty " + prefix);
    body.put("employeeCodePrefix", prefix);
    HttpResponse<String> res = admin.post("/api/v1/companies", json.writeValueAsString(body));
    assertThat(res.statusCode()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private UUID createUnit(UUID companyId, String name) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "U-" + SEQ.incrementAndGet());
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    HttpResponse<String> res =
        admin.post("/api/v1/companies/" + companyId + "/units", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private UUID createEmployee(UUID companyId, UUID unitId, String fullName) throws Exception {
    long seq = SEQ.incrementAndGet();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1995-05-15");
    body.put("gender", "MALE");
    body.put("nationalId", String.format("%012d", seq));
    body.put("email", "emp-" + seq + "@hrm.local");
    body.put("phone", "09" + String.format("%08d", seq % 100_000_000L));
    body.put("hireDate", "2024-01-10");
    body.put("jobTitle", "Nhân viên");
    HttpResponse<String> res = admin.post("/api/v1/employees", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private ApiClient client() {
    ApiClient c = new ApiClient(port);
    clients.add(c);
    return c;
  }
}
