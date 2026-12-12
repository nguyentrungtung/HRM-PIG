package vn.hrmpig.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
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

/** US-26 & US-27 (TASK-040): company document library folders, ACLs, versions, and 30-day trash. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class DocumentLibraryIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "lib-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(950_000_000_000L);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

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
              fakeBucket.put(inv.getArgument(1), inv.getArgument(3));
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any());
    when(storage.get(anyString(), anyString()))
        .thenAnswer(inv -> fakeBucket.getOrDefault(inv.getArgument(1), new byte[0]));
    doNothing().when(storage).delete(anyString(), anyString());
    doNothing().when(scanner).scan(anyString(), any());

    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    String adminEmail = "lib-admin-" + UUID.randomUUID() + "@hrm.local";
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
  void childFolderInheritsParentPermissionsAndResolvesHighestMatch() throws Exception {
    UUID companyId = createCompany("LIB1");
    UUID parentUnitId = createUnit(companyId, "Khối Vận hành", null);
    UUID childUnitId = createUnit(companyId, "Phòng Kế toán", parentUnitId);

    UUID empRoleId = createRole(companyId, "Nhân viên", List.of("DOCUMENTS:VIEW"));
    UUID leaderRoleId = createRole(companyId, "Lãnh đạo", List.of("DOCUMENTS:VIEW"));

    String empEmail = "lib-emp-" + SEQ.incrementAndGet() + "@hrm.local";
    createAccountWithRoleAndEmployee(companyId, childUnitId, empRoleId, empEmail);
    ApiClient empClient = client().login(empEmail, PASSWORD);

    // Create parent folder "Quy chế" + child folder "Biểu mẫu" (inheritParent = true)
    UUID quyCheId = createFolder(companyId, null, "Quy chế");
    UUID bieuMauId = createFolder(companyId, quyCheId, "Biểu mẫu");

    // Create restricted folder "Ban giám đốc" (inheritParent = false, only Lãnh đạo)
    UUID bgdId = createFolder(companyId, null, "Ban giám đốc");
    setPermissions(
        bgdId,
        false,
        List.of(Map.of("targetType", "ROLE", "targetId", leaderRoleId, "permission", "VIEW")));

    // Set "Quy chế" to ALL_COMPANY:VIEW -> employee sees Quy chế & Biểu mẫu, NOT Ban giám đốc
    setPermissions(
        quyCheId, false, List.of(Map.of("targetType", "ALL_COMPANY", "permission", "VIEW")));

    HttpResponse<String> treeRes = empClient.get("/api/v1/document-folders?companyId=" + companyId);
    assertThat(treeRes.statusCode()).isEqualTo(200);
    JsonNode tree = json.readTree(treeRes.body());
    assertThat(tree).hasSize(1);
    assertThat(tree.get(0).get("name").asText()).isEqualTo("Quy chế");
    assertThat(tree.get(0).get("effectivePermission").asText()).isEqualTo("VIEW");
    assertThat(tree.get(0).get("children").get(0).get("name").asText()).isEqualTo("Biểu mẫu");
    assertThat(tree.get(0).get("children").get(0).get("effectivePermission").asText())
        .isEqualTo("VIEW");

    // Employee trying to get permissions on Ban giám đốc gets 403 DOC_FOLDER_FORBIDDEN
    HttpResponse<String> forbiddenRes =
        empClient.get("/api/v1/document-folders/" + bgdId + "/permissions");
    assertThat(forbiddenRes.statusCode()).isEqualTo(403);
    assertThat(json.readTree(forbiddenRes.body()).get("code").asText())
        .isEqualTo("DOC_FOLDER_FORBIDDEN");

    // AC3: Change parent ACL to UNIT(parentUnitId):UPLOAD -> child inherits UPLOAD (highest match >
    // VIEW)
    setPermissions(
        quyCheId,
        false,
        List.of(
            Map.of("targetType", "ALL_COMPANY", "permission", "VIEW"),
            Map.of("targetType", "UNIT", "targetId", parentUnitId, "permission", "UPLOAD")));

    HttpResponse<String> updatedTree =
        empClient.get("/api/v1/document-folders?companyId=" + companyId);
    assertThat(updatedTree.statusCode()).isEqualTo(200);
    assertThat(
            json.readTree(updatedTree.body())
                .get(0)
                .get("children")
                .get(0)
                .get("effectivePermission")
                .asText())
        .isEqualTo("UPLOAD");

    // Change parent ACL to leaderRoleId only -> employee loses access to child too
    setPermissions(
        quyCheId,
        false,
        List.of(Map.of("targetType", "ROLE", "targetId", leaderRoleId, "permission", "VIEW")));
    HttpResponse<String> emptyTree =
        empClient.get("/api/v1/document-folders?companyId=" + companyId);
    assertThat(emptyTree.statusCode()).isEqualTo(200);
    assertThat(json.readTree(emptyTree.body())).isEmpty();
  }

  private UUID createCompany(String codePrefix) throws Exception {
    String code = codePrefix + "-" + SEQ.incrementAndGet();
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", "NV")));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private UUID createUnit(UUID companyId, String name, UUID parentId) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", "U-" + SEQ.incrementAndGet());
    body.put("name", name);
    body.put("type", "DEPARTMENT");
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    HttpResponse<String> res =
        admin.post("/api/v1/companies/" + companyId + "/units", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private UUID createRole(UUID companyId, String name, List<String> authorities) throws Exception {
    List<Map<String, String>> perms = new ArrayList<>();
    for (String auth : authorities) {
      String[] parts = auth.split(":");
      perms.add(Map.of("feature", parts[0], "action", parts[1]));
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("name", name + " " + SEQ.incrementAndGet());
    body.put("scope", "COMPANY");
    body.put("viewSensitive", false);
    body.put("permissions", perms);
    HttpResponse<String> res =
        admin.post("/api/v1/companies/" + companyId + "/roles", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private void createAccountWithRoleAndEmployee(
      UUID companyId, UUID unitId, UUID roleId, String email) throws Exception {
    Account acc =
        accounts.save(new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    owner.update(
        "insert into iam_role_assignment (id, group_id, company_id, account_id, role_id, unit_id,"
            + " created_at, updated_at, version) values (?, ?, ?, ?, ?, ?, ?, ?, 0)",
        UUID.randomUUID(),
        organization.groupId(),
        companyId,
        acc.getId(),
        roleId,
        unitId,
        Timestamp.from(Instant.now()),
        Timestamp.from(Instant.now()));

    long seq = SEQ.incrementAndGet();
    Map<String, Object> empBody = new LinkedHashMap<>();
    empBody.put("companyId", companyId);
    empBody.put("unitId", unitId);
    empBody.put("fullName", "Nhân viên " + seq);
    empBody.put("dateOfBirth", "1995-05-15");
    empBody.put("gender", "MALE");
    empBody.put("nationalId", String.format("%012d", seq));
    empBody.put("email", email);
    empBody.put("phone", "09" + String.format("%08d", seq % 100_000_000L));
    empBody.put("hireDate", "2024-01-10");
    empBody.put("jobTitle", "Nhân viên");
    HttpResponse<String> empRes = admin.post("/api/v1/employees", json.writeValueAsString(empBody));
    assertThat(empRes.statusCode()).as(empRes.body()).isEqualTo(201);
  }

  private UUID createFolder(UUID companyId, UUID parentId, String name) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("name", name);
    if (parentId != null) {
      body.put("parentId", parentId);
    }
    HttpResponse<String> res =
        admin.post("/api/v1/document-folders", json.writeValueAsString(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private void setPermissions(
      UUID folderId, boolean inheritParent, List<Map<String, Object>> entries) throws Exception {
    HttpResponse<String> res =
        admin.put(
            "/api/v1/document-folders/" + folderId + "/permissions",
            json.writeValueAsString(Map.of("inheritParent", inheritParent, "entries", entries)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
  }

  private ApiClient client() {
    ApiClient c = new ApiClient(port);
    clients.add(c);
    return c;
  }
}
