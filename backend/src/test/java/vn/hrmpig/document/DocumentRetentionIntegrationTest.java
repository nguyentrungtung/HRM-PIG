package vn.hrmpig.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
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
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;

/**
 * BR-43 / ADR-0015 (TASK-073): non-mandatory documents of employees who left over 2 years ago are
 * restricted to Data Admin ({@code PRIVACY:VIEW} + {@code DOCUMENTS:VIEW}), while mandatory types
 * ({@code CONTRACT_SCAN}, {@code DECISION}) and employees within 2 years remain accessible to HR.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class DocumentRetentionIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(914_000_000_000L);
  private static final byte[] PDF_BYTES =
      "%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private final Map<String, byte[]> fakeBucket = new ConcurrentHashMap<>();
  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String unitId;

  @BeforeEach
  void setUp() {
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("employee-docs");
    when(storage.presignedGetUrl(anyString(), anyString(), anyString(), anyString()))
        .thenReturn(Optional.empty());
    org.mockito.Mockito.doAnswer(
            inv -> {
              fakeBucket.put(inv.getArgument(1), ((InputStream) inv.getArgument(3)).readAllBytes());
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any(), org.mockito.ArgumentMatchers.anyLong());
    when(storage.open(anyString(), anyString()))
        .thenAnswer(inv ->
            new ByteArrayInputStream(fakeBucket.getOrDefault(inv.getArgument(1), new byte[0])));
    doNothing().when(storage).delete(anyString(), anyString());
    doNothing().when(scanner).scan(anyString(), any());

    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);
    owner = HrFixture.owner();
    companyId = fx.newCompany("DR" + HrFixture.suffix().substring(0, 6));
    unitId = fx.newUnit(companyId, "UD" + HrFixture.suffix(), "Phòng Pháp chế");
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void restrictsNonMandatoryDocumentsAfterTwoYearsToDataAdmin() {
    JsonNode types = fx.read(fx.admin().get("/api/v1/document-types?companyId=" + companyId));
    final String cccdTypeId = findTypeId(types, "CCCD_SCAN", false);
    final String contractTypeId = findTypeId(types, "CONTRACT_SCAN", true);
    findTypeId(types, "DECISION", true);
    findTypeId(types, "DEGREE", false);

    // Also verify mandatory flag can be updated via document-type API
    JsonNode customCreated =
        fx.read(
            fx.admin()
                .post(
                    "/api/v1/document-types?companyId=" + companyId,
                    fx.write(
                        Map.of(
                            "code",
                            "CUSTOM_" + SEQ.incrementAndGet(),
                            "name",
                            "Hồ sơ bổ sung",
                            "sensitive",
                            false,
                            "requiresExpiry",
                            false,
                            "mandatory",
                            true))));
    assertThat(customCreated.get("mandatory").asBoolean()).isTrue();
    JsonNode customUpdated =
        fx.read(
            fx.admin()
                .put(
                    "/api/v1/document-types/" + customCreated.get("id").asString(),
                    fx.write(
                        Map.of(
                            "code",
                            customCreated.get("code").asString(),
                            "name",
                            "Hồ sơ bổ sung",
                            "sensitive",
                            false,
                            "requiresExpiry",
                            false,
                            "active",
                            true,
                            "mandatory",
                            false))));
    assertThat(customUpdated.get("mandatory").asBoolean()).isFalse();

    String empX = newEmployee("2018-01-01");
    String empY = newEmployee("2018-01-01");

    final String oldEmpCccdDocId = uploadDoc(empX, cccdTypeId, "cccd-x.pdf", "2030-01-01");
    final String oldEmpContractDocId = uploadDoc(empX, contractTypeId, "hdld-x.pdf", "2030-01-01");
    final String recentEmpCccdDocId = uploadDoc(empY, cccdTypeId, "cccd-y.pdf", "2030-01-01");

    LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
    owner.update(
        "update emp_employee set status = 'TERMINATED', leaving_on = ?, leaving_reason = 'Nghỉ'"
            + " where id = ?::uuid",
        today.minusYears(2).minusDays(1),
        empX);
    owner.update(
        "update emp_employee set status = 'TERMINATED', leaving_on = ?, leaving_reason = 'Nghỉ'"
            + " where id = ?::uuid",
        today.minusYears(2),
        empY);

    ApiClient hr = fx.userWithRole(companyId, "HR");
    final ApiClient dataAdmin = createDataAdminClient();

    // HR and SYSTEM_ADMIN see canAccess=false on X's CCCD_SCAN (>2y, non-mandatory) and get 403
    // DOC_RETENTION_RESTRICTED on download/content/delete
    for (ApiClient restrictedCaller : List.of(hr, fx.admin())) {
      JsonNode oldEmpDocs =
          fx.read(restrictedCaller.get("/api/v1/employees/" + empX + "/documents"));
      JsonNode oldEmpCccd = findDoc(oldEmpDocs, oldEmpCccdDocId);
      JsonNode oldEmpContract = findDoc(oldEmpDocs, oldEmpContractDocId);
      assertThat(oldEmpCccd.get("canAccess").asBoolean()).isFalse();
      assertThat(oldEmpCccd.get("originalName").asString()).doesNotContain("cccd-x.pdf");
      assertThat(oldEmpContract.get("canAccess").asBoolean()).isTrue();

      HttpResponse<String> dlUrl =
          restrictedCaller.get("/api/v1/documents/" + oldEmpCccdDocId + "/download-url");
      assertThat(dlUrl.statusCode()).isEqualTo(403);
      assertThat(dlUrl.body()).contains("DOC_RETENTION_RESTRICTED");

      HttpResponse<byte[]> content =
          restrictedCaller.getBytes("/api/v1/documents/" + oldEmpCccdDocId + "/content");
      assertThat(content.statusCode()).isEqualTo(403);

      HttpResponse<String> del = restrictedCaller.delete("/api/v1/documents/" + oldEmpCccdDocId);
      assertThat(del.statusCode()).isEqualTo(403);
      assertThat(del.body()).contains("DOC_RETENTION_RESTRICTED");
    }

    // HR can still access X's mandatory CONTRACT_SCAN and Y's CCCD_SCAN (<= 2y boundary)
    assertThat(hr.get("/api/v1/documents/" + oldEmpContractDocId + "/download-url").statusCode())
        .isEqualTo(200);
    assertThat(hr.get("/api/v1/documents/" + recentEmpCccdDocId + "/download-url").statusCode())
        .isEqualTo(200);

    // Data Admin (PRIVACY:VIEW + DOCUMENTS:VIEW) can view and download X's CCCD_SCAN
    JsonNode daDocs = fx.read(dataAdmin.get("/api/v1/employees/" + empX + "/documents"));
    JsonNode daCccd = findDoc(daDocs, oldEmpCccdDocId);
    assertThat(daCccd.get("canAccess").asBoolean()).isTrue();
    assertThat(daCccd.get("originalName").asString()).isEqualTo("cccd-x.pdf");
    assertThat(dataAdmin.get("/api/v1/documents/" + oldEmpCccdDocId + "/download-url").statusCode())
        .isEqualTo(200);
    assertThat(dataAdmin.getBytes("/api/v1/documents/" + oldEmpCccdDocId + "/content").statusCode())
        .isEqualTo(200);
  }

  private String newEmployee(String hireDate) {
    String email = "doc-emp-" + SEQ.incrementAndGet() + "@example.com";
    String nationalId = String.format("%012d", SEQ.incrementAndGet());
    Map<String, Object> body = HrFixture.profile(companyId, unitId, nationalId, email);
    body.put("hireDate", hireDate);
    HttpResponse<String> created = fx.admin().post("/api/v1/employees", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return fx.read(created).get("id").asString();
  }

  private String uploadDoc(String empId, String docTypeId, String filename, String expiresAt) {
    HttpResponse<String> uploaded =
        fx.admin()
            .postMultipart(
                "/api/v1/employees/"
                    + empId
                    + "/documents?docTypeId="
                    + docTypeId
                    + "&expiresAt="
                    + expiresAt,
                "file",
                filename,
                "application/pdf",
                PDF_BYTES);
    assertThat(uploaded.statusCode()).as(uploaded.body()).isEqualTo(201);
    return fx.read(uploaded).get("id").asString();
  }

  private ApiClient createDataAdminClient() {
    HttpResponse<String> createdRole =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                fx.write(
                    Map.of(
                        "name",
                        "Quản trị dữ liệu",
                        "scope",
                        "COMPANY",
                        "viewSensitive",
                        false,
                        "permissions",
                        List.of(
                            Map.of("feature", "PRIVACY", "action", "VIEW"),
                            Map.of("feature", "DOCUMENTS", "action", "VIEW"),
                            Map.of("feature", "EMPLOYEES", "action", "VIEW")))));
    assertThat(createdRole.statusCode()).as(createdRole.body()).isEqualTo(201);
    String roleId = fx.read(createdRole).get("id").asString();
    String email = fx.accountWithEmail("doc-da-" + SEQ.incrementAndGet() + "@example.com");
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id,"
            + " unit_id, created_at, updated_at, version) select ?::uuid, ?, ?::uuid, a.id,"
            + " ?::uuid, null, now(), now(), 0 from iam_account a where a.email = ?",
        UUID.randomUUID().toString(),
        organization.groupId(),
        companyId,
        roleId,
        email);
    return fx.login(email);
  }

  private static String findTypeId(JsonNode types, String code, boolean expectedMandatory) {
    for (JsonNode t : types) {
      if (t.get("code").asString().equals(code)) {
        assertThat(t.get("mandatory").asBoolean())
            .as("mandatory of " + code)
            .isEqualTo(expectedMandatory);
        return t.get("id").asString();
      }
    }
    throw new AssertionError("Missing document type: " + code);
  }

  private static JsonNode findDoc(JsonNode docs, String docId) {
    for (JsonNode d : docs) {
      if (d.get("id").asString().equals(docId)) {
        return d;
      }
    }
    throw new AssertionError("Missing document: " + docId);
  }
}
