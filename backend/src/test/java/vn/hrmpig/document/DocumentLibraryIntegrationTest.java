package vn.hrmpig.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import vn.hrmpig.document.internal.service.DocumentErrorCode;
import vn.hrmpig.document.internal.service.DocumentTrashService;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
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
  private static final byte[] PDF_V1 =
      "%PDF-1.7\n%v1\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);
  private static final byte[] PDF_V2 =
      "%PDF-1.7\n%v2-updated\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private DocumentTrashService trashService;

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
        .put(anyString(), anyString(), anyString(), any(), anyLong());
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

  @Test
  void employeeSeesCompanyWideFolderAndDocuments() throws Exception {
    UUID companyId = createCompany("LIB2");
    UUID unitId = createUnit(companyId, "Phòng Hành chính", null);
    UUID empRoleId = createRole(companyId, "Nhân viên", List.of("DOCUMENTS:VIEW"));
    String empEmail = "lib-emp-" + SEQ.incrementAndGet() + "@hrm.local";
    createAccountWithRoleAndEmployee(companyId, unitId, empRoleId, empEmail);
    ApiClient empClient = client().login(empEmail, PASSWORD);

    UUID folderId = createFolder(companyId, null, "Quy chế");
    setPermissions(
        folderId, false, List.of(Map.of("targetType", "ALL_COMPANY", "permission", "VIEW")));
    UUID docId = uploadLibraryDoc(admin, folderId, "noi-quy.pdf", "application/pdf", PDF_V1);

    HttpResponse<String> listRes =
        empClient.get("/api/v1/document-folders/" + folderId + "/documents");
    assertThat(listRes.statusCode()).isEqualTo(200);
    JsonNode docs = json.readTree(listRes.body());
    assertThat(docs).hasSize(1);
    assertThat(docs.get(0).get("id").asText()).isEqualTo(docId.toString());
    assertThat(docs.get(0).get("name").asText()).isEqualTo("noi-quy.pdf");

    HttpResponse<String> dlRes =
        empClient.get("/api/v1/library-documents/" + docId + "/download-url");
    assertThat(dlRes.statusCode()).isEqualTo(200);
    assertThat(json.readTree(dlRes.body()).get("previewable").asBoolean()).isTrue();
  }

  @Test
  void deniesFolderAndDocumentWhenRoleNotGranted() throws Exception {
    UUID companyId = createCompany("LIB3");
    UUID unitId = createUnit(companyId, "Phòng Kinh doanh", null);
    UUID empRoleId = createRole(companyId, "Nhân viên", List.of("DOCUMENTS:VIEW"));
    UUID leaderRoleId = createRole(companyId, "Lãnh đạo", List.of("DOCUMENTS:VIEW"));
    String empEmail = "lib-emp-" + SEQ.incrementAndGet() + "@hrm.local";
    createAccountWithRoleAndEmployee(companyId, unitId, empRoleId, empEmail);
    ApiClient empClient = client().login(empEmail, PASSWORD);

    UUID bgdId = createFolder(companyId, null, "Ban giám đốc");
    setPermissions(
        bgdId,
        false,
        List.of(Map.of("targetType", "ROLE", "targetId", leaderRoleId, "permission", "VIEW")));
    UUID secretDocId = uploadLibraryDoc(admin, bgdId, "chien-luoc.pdf", "application/pdf", PDF_V1);

    HttpResponse<String> folderRes =
        empClient.get("/api/v1/document-folders/" + bgdId + "/documents");
    assertThat(folderRes.statusCode()).isEqualTo(403);
    assertThat(json.readTree(folderRes.body()).get("code").asText())
        .isEqualTo("DOC_FOLDER_FORBIDDEN");

    HttpResponse<String> docRes =
        empClient.get("/api/v1/library-documents/" + secretDocId + "/download-url");
    assertThat(docRes.statusCode()).isEqualTo(403);
    assertThat(json.readTree(docRes.body()).get("code").asText()).isEqualTo("DOC_FOLDER_FORBIDDEN");
  }

  @Test
  void createsNewVersionOnDuplicateNameAndRestoresOldVersion() throws Exception {
    UUID companyId = createCompany("LIB4");
    UUID folderId = createFolder(companyId, null, "Quy chế lương");

    UUID docId = uploadLibraryDoc(admin, folderId, "Quy che luong.pdf", "application/pdf", PDF_V1);
    UUID docId2 = uploadLibraryDoc(admin, folderId, "Quy che luong.pdf", "application/pdf", PDF_V2);
    assertThat(docId2).isEqualTo(docId);

    HttpResponse<String> verRes = admin.get("/api/v1/library-documents/" + docId + "/versions");
    assertThat(verRes.statusCode()).isEqualTo(200);
    JsonNode versions = json.readTree(verRes.body());
    assertThat(versions).hasSize(2);
    assertThat(versions.get(0).get("versionNumber").asInt()).isEqualTo(2);
    assertThat(versions.get(1).get("versionNumber").asInt()).isEqualTo(1);

    HttpResponse<String> v1Bytes =
        admin.get("/api/v1/library-documents/" + docId + "/content?version=1");
    assertThat(v1Bytes.statusCode()).isEqualTo(200);
    assertThat(v1Bytes.body().getBytes(StandardCharsets.US_ASCII)).isEqualTo(PDF_V1);

    // Restore v1 -> creates v3 preserving v2
    HttpResponse<String> restoreRes =
        admin.post("/api/v1/library-documents/" + docId + "/versions/1/restore", "{}");
    assertThat(restoreRes.statusCode()).as(restoreRes.body()).isEqualTo(200);
    assertThat(json.readTree(restoreRes.body()).get("currentVersion").asInt()).isEqualTo(3);

    HttpResponse<String> afterRestore =
        admin.get("/api/v1/library-documents/" + docId + "/versions");
    assertThat(json.readTree(afterRestore.body())).hasSize(3);
  }

  @Test
  void movesDeletedDocumentToTrashAndRestoresWithin30Days() throws Exception {
    UUID companyId = createCompany("LIB5");
    UUID folderId = createFolder(companyId, null, "Biểu mẫu");
    UUID docId = uploadLibraryDoc(admin, folderId, "don-nghi.pdf", "application/pdf", PDF_V1);

    HttpResponse<String> delRes = admin.delete("/api/v1/library-documents/" + docId);
    assertThat(delRes.statusCode()).isEqualTo(204);

    HttpResponse<String> activeList =
        admin.get("/api/v1/document-folders/" + folderId + "/documents");
    assertThat(json.readTree(activeList.body())).isEmpty();

    HttpResponse<String> trashList =
        admin.get("/api/v1/library-documents/trash?companyId=" + companyId);
    assertThat(trashList.statusCode()).isEqualTo(200);
    assertThat(json.readTree(trashList.body())).hasSize(1);
    assertThat(json.readTree(trashList.body()).get(0).get("id").asText())
        .isEqualTo(docId.toString());

    HttpResponse<String> restoreRes =
        admin.post("/api/v1/library-documents/" + docId + "/restore", "{}");
    assertThat(restoreRes.statusCode()).isEqualTo(200);

    HttpResponse<String> activeAfterRestore =
        admin.get("/api/v1/document-folders/" + folderId + "/documents");
    assertThat(json.readTree(activeAfterRestore.body())).hasSize(1);
  }

  @Test
  void uploadsNewFormats() throws Exception {
    UUID companyId = createCompany("LIB7");
    UUID folderId = createFolder(companyId, null, "Tài liệu đào tạo");
    byte[] pptx = zip("[Content_Types].xml", "<Types/>", "ppt/presentation.xml", "<p/>");
    byte[] archive = zip("hop-dong/a.txt", "noi dung");
    byte[] webp = "RIFF$\u0000\u0000\u0000WEBPVP8 ".getBytes(StandardCharsets.ISO_8859_1);

    assertThat(uploadedType(folderId, "dao-tao.pptx", pptx))
        .isEqualTo("application/vnd.openxmlformats-officedocument.presentationml.presentation");
    assertThat(uploadedType(folderId, "ho-so.zip", archive)).isEqualTo("application/zip");
    HttpResponse<String> res =
        admin.postMultipart(
            "/api/v1/document-folders/" + folderId + "/documents",
            "file",
            "anh.webp",
            "image/webp",
            webp);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    assertThat(json.readTree(res.body()).get("contentType").asText()).isEqualTo("image/webp");
    assertThat(json.readTree(res.body()).get("previewable").asBoolean()).isTrue();
  }

  @Test
  void streamsContentDownload() throws Exception {
    UUID companyId = createCompany("LIB8");
    UUID folderId = createFolder(companyId, null, "Hợp đồng");
    UUID docId = uploadLibraryDoc(admin, folderId, "hop-dong.pdf", "application/pdf", PDF_V1);

    HttpResponse<String> res = admin.get("/api/v1/library-documents/" + docId + "/content");

    assertThat(res.statusCode()).isEqualTo(200);
    assertThat(res.body().getBytes(StandardCharsets.US_ASCII)).isEqualTo(PDF_V1);
    assertThat(res.headers().firstValueAsLong("Content-Length")).hasValue(PDF_V1.length);
    assertThat(res.headers().firstValue("X-Content-Type-Options")).hasValue("nosniff");
    verify(storage, never()).get(anyString(), anyString());
  }

  @Test
  void failsClosedWhenScanFails() throws Exception {
    UUID companyId = createCompany("LIB9");
    UUID folderId = createFolder(companyId, null, "Công văn đến");
    doThrow(new BusinessException(DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE, "clamd down"))
        .when(scanner)
        .scan(anyString(), any());

    HttpResponse<String> res =
        admin.postMultipart(
            "/api/v1/document-folders/" + folderId + "/documents",
            "file",
            "cong-van.pdf",
            "application/pdf",
            PDF_V1);

    assertThat(res.statusCode()).isEqualTo(503);
    verify(storage, never()).put(anyString(), anyString(), anyString(), any(), anyLong());
    assertThat(admin.get("/api/v1/document-folders/" + folderId + "/documents").body())
        .isEqualTo("[]");
  }

  private String uploadedType(UUID folderId, String filename, byte[] bytes) throws Exception {
    HttpResponse<String> res =
        admin.postMultipart(
            "/api/v1/document-folders/" + folderId + "/documents",
            "file",
            filename,
            "application/octet-stream",
            bytes);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return json.readTree(res.body()).get("contentType").asText();
  }

  private static byte[] zip(String... nameContentPairs) throws java.io.IOException {
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    try (java.util.zip.ZipOutputStream zip = new java.util.zip.ZipOutputStream(out)) {
      for (int i = 0; i < nameContentPairs.length; i += 2) {
        zip.putNextEntry(new java.util.zip.ZipEntry(nameContentPairs[i]));
        zip.write(nameContentPairs[i + 1].getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
      }
    }
    return out.toByteArray();
  }

  @Test
  void rejectsExeUploadInLibraryFolder() throws Exception {
    UUID companyId = createCompany("LIB6");
    UUID folderId = createFolder(companyId, null, "Công văn");
    byte[] exeBytes = "MZ\u0090\u0000fake-exe".getBytes(StandardCharsets.ISO_8859_1);

    HttpResponse<String> res =
        admin.postMultipart(
            "/api/v1/document-folders/" + folderId + "/documents",
            "file",
            "malware.exe",
            "application/octet-stream",
            exeBytes);
    assertThat(res.statusCode()).isEqualTo(400);
    assertThat(json.readTree(res.body()).get("code").asText()).isEqualTo("DOC_UNSUPPORTED_TYPE");
  }

  @Test
  void purgesExpiredTrashAfter30DaysAndIsolatesCompany() throws Exception {
    UUID companyA = createCompany("LIB7A");
    UUID folderA = createFolder(companyA, null, "Kho A");

    UUID oldDocId = uploadLibraryDoc(admin, folderA, "old.pdf", "application/pdf", PDF_V1);
    UUID recentDocId = uploadLibraryDoc(admin, folderA, "recent.pdf", "application/pdf", PDF_V2);

    assertThat(admin.delete("/api/v1/library-documents/" + oldDocId).statusCode()).isEqualTo(204);
    assertThat(admin.delete("/api/v1/library-documents/" + recentDocId).statusCode())
        .isEqualTo(204);

    // Backdate oldDocId deleted_at to 31 days ago
    owner.update(
        "update doc_library_document set deleted_at = ? where id = ?",
        Timestamp.from(Instant.now().minus(31, ChronoUnit.DAYS)),
        oldDocId);

    int purged = trashService.purgeExpiredTrash(Instant.now());
    assertThat(purged).isGreaterThanOrEqualTo(1);

    HttpResponse<String> trashA =
        admin.get("/api/v1/library-documents/trash?companyId=" + companyA);
    assertThat(json.readTree(trashA.body())).hasSize(1);
    assertThat(json.readTree(trashA.body()).get(0).get("id").asText())
        .isEqualTo(recentDocId.toString());

    // Company B user cannot see Company A folder
    UUID companyB = createCompany("LIB7B");
    UUID unitB = createUnit(companyB, "Phòng B", null);
    UUID roleB = createRole(companyB, "NV B", List.of("DOCUMENTS:VIEW"));
    String emailB = "lib-b-" + SEQ.incrementAndGet() + "@hrm.local";
    createAccountWithRoleAndEmployee(companyB, unitB, roleB, emailB);
    ApiClient clientB = client().login(emailB, PASSWORD);
    assertThat(clientB.get("/api/v1/document-folders/" + folderA + "/documents").statusCode())
        .isEqualTo(404);
  }

  private UUID uploadLibraryDoc(
      ApiClient actor, UUID folderId, String filename, String contentType, byte[] bytes)
      throws Exception {
    HttpResponse<String> res =
        actor.postMultipart(
            "/api/v1/document-folders/" + folderId + "/documents",
            "file",
            filename,
            contentType,
            bytes);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private UUID createCompany(String codePrefix) throws Exception {
    String code = codePrefix + "-" + SEQ.incrementAndGet();
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            json.writeValueAsString(
                Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", codePrefix)));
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
