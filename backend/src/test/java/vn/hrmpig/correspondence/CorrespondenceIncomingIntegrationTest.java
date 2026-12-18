package vn.hrmpig.correspondence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.correspondence.internal.service.CorrespondenceOverdueScheduler;
import vn.hrmpig.document.internal.service.DocumentErrorCode;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.WorkflowNotificationFixture;
import vn.hrmpig.support.WorkflowNotificationFixture.Person;

/**
 * US-42 / UC-25 / BR-34 (TASK-071): incoming correspondence registration, sequential numbering,
 * assignment notifications, overdue scheduler reminders, completion, and tenant/scope security.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class CorrespondenceIncomingIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(910_000_000_000L);
  private static final ZoneId VN = ZoneId.of("Asia/Ho_Chi_Minh");
  private static final byte[] PDF_BYTES =
      "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;
  @Autowired private CorrespondenceOverdueScheduler scheduler;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private final Map<String, byte[]> fakeBucket = new ConcurrentHashMap<>();
  private WorkflowNotificationFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String unitA;
  private String unitB;
  private ApiClient hrClient;
  private Person manager;
  private ApiClient managerClient;
  private Person staffX;
  private ApiClient assigneeClient;
  private Person staffY;
  private ApiClient otherClient;
  private Person otherUnitStaff;

  @BeforeEach
  void setUp() {
    reset(scanner, storage);
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(scanner).scan(anyString(), any());
    doNothing().when(storage).delete(anyString(), anyString());
    org.mockito.Mockito.doAnswer(
            inv -> {
              fakeBucket.put(
                  inv.getArgument(1), ((java.io.InputStream) inv.getArgument(3)).readAllBytes());
              return null;
            })
        .when(storage)
        .put(anyString(), anyString(), anyString(), any(), org.mockito.ArgumentMatchers.anyLong());
    when(storage.get(anyString(), anyString()))
        .thenAnswer(inv -> fakeBucket.get(inv.getArgument(1)));

    owner =
        new JdbcTemplate(
            new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    fx =
        new WorkflowNotificationFixture(
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "corin");
    companyId = fx.newCompany("CI");
    unitA = fx.newUnit(companyId, "Phòng Hành chính");
    unitB = fx.newUnit(companyId, "Phòng Kỹ thuật");

    hrClient = fx.userWithRole(companyId, "HR");
    manager =
        fx.newUnitScopedPerson(
            companyId, unitA, "Nguyễn Lãnh Đạo", fx.roleId(companyId, "Quản lý"));
    managerClient = fx.login(manager.email());
    String clerkRole = "Nhân viên văn thư";
    fx.createSelfRole(
        companyId,
        clerkRole,
        List.of(
            Map.of("feature", "CORRESPONDENCE", "action", "VIEW"),
            Map.of("feature", "CORRESPONDENCE", "action", "CREATE"),
            Map.of("feature", "ANNOUNCEMENTS", "action", "VIEW")));
    staffX = fx.newPerson(companyId, unitA, "Trần Nhân Viên X", clerkRole, manager.id());
    assigneeClient = fx.login(staffX.email());
    staffY = fx.newPerson(companyId, unitA, "Lê Nhân Viên Y", clerkRole, manager.id());
    otherClient = fx.login(staffY.email());
    otherUnitStaff = fx.newPerson(companyId, unitB, "Phạm Kỹ Thuật", clerkRole, null);
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void registersIncomingLetterWithSequentialNumber() {
    String registerId = createRegister(companyId, "INCOMING", "Sổ đến 2027", "CVD", 2027, true);
    owner.update("update cor_register set current_number = 15 where id = ?::uuid", registerId);

    // Attachment validation: empty file & unsupported format & ClamAV unavailable
    HttpResponse<String> emptyFile =
        hrClient.postMultipart(
            "/api/v1/companies/" + companyId + "/correspondence/attachments?kind=SCAN",
            "file",
            "empty.pdf",
            "application/pdf",
            new byte[0]);
    assertThat(emptyFile.statusCode()).isEqualTo(400);
    assertThat(fx.read(emptyFile).get("code").asString()).isEqualTo("COR_EMPTY_FILE");

    HttpResponse<String> badExe =
        hrClient.postMultipart(
            "/api/v1/companies/" + companyId + "/correspondence/attachments?kind=SCAN",
            "file",
            "bad.exe",
            "application/octet-stream",
            "MZbad".getBytes(StandardCharsets.US_ASCII));
    assertThat(badExe.statusCode()).isEqualTo(400);
    assertThat(fx.read(badExe).get("code").asString()).isEqualTo("DOC_UNSUPPORTED_TYPE");

    doThrow(new BusinessException(DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE, "ClamAV down"))
        .when(scanner)
        .scan(anyString(), any());
    HttpResponse<String> clamDown =
        hrClient.postMultipart(
            "/api/v1/companies/" + companyId + "/correspondence/attachments?kind=SCAN",
            "file",
            "scan.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(clamDown.statusCode()).isEqualTo(503);
    assertThat(fx.read(clamDown).get("code").asString()).isEqualTo("DOC_VIRUS_SCAN_UNAVAILABLE");
    doNothing().when(scanner).scan(anyString(), any());

    String attachmentId = uploadScan(hrClient, companyId);

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("registerId", registerId);
    body.put("originalNumber", "123/CV-BXD");
    body.put("documentDate", "2027-03-10");
    body.put("receivedDate", "2027-03-11");
    body.put("sender", "Sở Xây dựng");
    body.put("subject", "Hướng dẫn định mức");
    body.put("content", "Nội dung hướng dẫn");
    body.put("scanAttachmentId", attachmentId);

    HttpResponse<String> created =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/correspondence/incoming", fx.write(body));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode letter = fx.read(created);
    assertThat(letter.get("number").asInt()).isEqualTo(16);
    assertThat(letter.get("year").asInt()).isEqualTo(2027);
    assertThat(letter.get("formattedNumber").asString()).isEqualTo("16/2027/CVD");
    assertThat(letter.get("status").asString()).isEqualTo("NEW");
    assertThat(letter.get("scanAttachmentId").asString()).isEqualTo(attachmentId);

    Integer regCurrent =
        owner.queryForObject(
            "select current_number from cor_register where id = ?::uuid",
            Integer.class,
            registerId);
    assertThat(regCurrent).isEqualTo(16);

    // Update metadata while keeping number, year, registerId immutable; stale version -> 409
    String letterId = letter.get("id").asString();
    long version = letter.get("version").asLong();
    Map<String, Object> updateBody = new LinkedHashMap<>();
    updateBody.put("originalNumber", "123/CV-BXD-BS");
    updateBody.put("documentDate", "2027-03-10");
    updateBody.put("receivedDate", "2027-03-11");
    updateBody.put("sender", "Sở Xây dựng Hà Nội");
    updateBody.put("subject", "Hướng dẫn định mức (cập nhật)");
    updateBody.put("scanAttachmentId", attachmentId);
    updateBody.put("version", version);

    HttpResponse<String> updated =
        hrClient.put("/api/v1/correspondence/incoming/" + letterId, fx.write(updateBody));
    assertThat(updated.statusCode()).as(updated.body()).isEqualTo(200);
    assertThat(fx.read(updated).get("number").asInt()).isEqualTo(16);
    assertThat(fx.read(updated).get("formattedNumber").asString()).isEqualTo("16/2027/CVD");
    assertThat(fx.read(updated).get("subject").asString())
        .isEqualTo("Hướng dẫn định mức (cập nhật)");

    HttpResponse<String> stale =
        hrClient.put("/api/v1/correspondence/incoming/" + letterId, fx.write(updateBody));
    assertThat(stale.statusCode()).isEqualTo(409);
  }

  @Test
  void assignsIncomingLetterAndNotifiesAssignee() {
    String registerId = createRegister(companyId, "INCOMING", "Sổ đến 2027", "CVD", 2027, true);
    owner.update("update cor_register set current_number = 15 where id = ?::uuid", registerId);
    JsonNode letter = registerSampleIncoming(registerId, "123/CV-BXD", "Hướng dẫn định mức");
    String letterId = letter.get("id").asString();

    clearInvocations(mail);
    HttpResponse<String> assigned =
        managerClient.post(
            "/api/v1/correspondence/incoming/" + letterId + "/assign",
            fx.write(
                Map.of(
                    "assigneeEmployeeId",
                    staffX.id(),
                    "instruction",
                    "Kiểm tra và phản hồi trước hạn",
                    "dueDate",
                    "2027-03-20")));
    assertThat(assigned.statusCode()).as(assigned.body()).isEqualTo(200);
    JsonNode detail = fx.read(assigned);
    assertThat(detail.get("status").asString()).isEqualTo("IN_PROGRESS");
    assertThat(detail.get("assignments")).hasSize(1);
    assertThat(detail.get("assignments").get(0).get("status").asString()).isEqualTo("PENDING");
    assertThat(detail.get("assignments").get(0).get("dueDate").asString()).isEqualTo("2027-03-20");

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode notifications =
              fx.read(
                  assigneeClient.get("/api/v1/companies/" + companyId + "/notifications?size=20"));
          assertThat(notifications.get("content")).isNotEmpty();
          JsonNode first = notifications.get("content").get(0);
          assertThat(first.get("kind").asString()).isEqualTo("CORRESPONDENCE_ASSIGNED");
          assertThat(first.get("link").asString())
              .isEqualTo("/correspondence/incoming/" + letterId);
          verify(mail, atLeastOnce()).send(any(SimpleMailMessage.class));
        });
  }

  @Test
  void remindsOverdueAssignmentOnceAfterDueDate() {
    String registerId = createRegister(companyId, "INCOMING", "Sổ đến", null, 2027, true);
    JsonNode letter = registerSampleIncoming(registerId, "99/CV", "Công văn quá hạn");
    String letterId = letter.get("id").asString();
    LocalDate yesterdayVn = LocalDate.now(VN).minusDays(1);

    HttpResponse<String> assigned =
        managerClient.post(
            "/api/v1/correspondence/incoming/" + letterId + "/assign",
            fx.write(
                Map.of(
                    "assigneeEmployeeId",
                    staffX.id(),
                    "instruction",
                    "Xử lý gấp",
                    "dueDate",
                    yesterdayVn.toString())));
    assertThat(assigned.statusCode()).as(assigned.body()).isEqualTo(200);
    final String assignmentId = fx.read(assigned).get("assignments").get(0).get("id").asString();

    // Wait for initial assign notification first so we can verify reminder count cleanly
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode notifs =
              fx.read(
                  assigneeClient.get("/api/v1/companies/" + companyId + "/notifications?size=20"));
          assertThat(notifs.get("content")).hasSize(1);
        });

    clearInvocations(mail);
    scheduler.scheduledRun();

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode notifs =
              fx.read(
                  assigneeClient.get("/api/v1/companies/" + companyId + "/notifications?size=20"));
          assertThat(countKind(notifs, "CORRESPONDENCE_REMINDER")).isEqualTo(1);
          verify(mail, atLeastOnce()).send(any(SimpleMailMessage.class));
        });

    String remindedAt =
        owner.queryForObject(
            "select reminded_at::text from cor_assignment where id = ?::uuid",
            String.class,
            assignmentId);
    assertThat(remindedAt).isNotBlank();

    // Idempotent: second scan must NOT send a duplicate reminder
    int secondPass = scheduler.scanOverdue(LocalDate.now(VN));
    assertThat(secondPass).isZero();
    JsonNode afterSecond =
        fx.read(assigneeClient.get("/api/v1/companies/" + companyId + "/notifications?size=20"));
    assertThat(countKind(afterSecond, "CORRESPONDENCE_REMINDER")).isEqualTo(1);
  }

  @Test
  void completesAssignmentAndClosesIncomingLetter() {
    String reg1 = createRegister(companyId, "INCOMING", "Sổ chính", "CVD", 2027, true);
    final String reg2 = createRegister(companyId, "INCOMING", "Sổ phụ", "CVP", 2027, true);
    JsonNode listRegs =
        fx.read(hrClient.get("/api/v1/companies/" + companyId + "/correspondence/registers"));
    long defaultCount = 0;
    for (JsonNode r : listRegs) {
      if (r.get("isDefault").asBoolean()) {
        defaultCount++;
      }
    }
    assertThat(defaultCount).isEqualTo(1);

    // Update reg1 to re-claim default
    long reg1Ver =
        listRegs.get(0).get("id").asString().equals(reg1)
            ? listRegs.get(0).get("version").asLong()
            : listRegs.get(1).get("version").asLong();
    HttpResponse<String> updatedReg =
        hrClient.put(
            "/api/v1/correspondence/registers/" + reg1,
            fx.write(
                Map.of(
                    "name",
                    "Sổ chính",
                    "code",
                    "CVD",
                    "active",
                    true,
                    "isDefault",
                    true,
                    "version",
                    reg1Ver)));
    assertThat(updatedReg.statusCode()).isEqualTo(200);
    assertThat(reg2).isNotNull();

    String scanId = uploadScan(hrClient, companyId);
    JsonNode letter = registerSampleIncoming(reg1, "55/CV", "Công văn hoàn thành", scanId);
    String letterId = letter.get("id").asString();

    HttpResponse<String> assigned =
        managerClient.post(
            "/api/v1/correspondence/incoming/" + letterId + "/assign",
            fx.write(
                Map.of(
                    "assigneeEmployeeId",
                    staffX.id(),
                    "instruction",
                    "Hoàn tất hồ sơ",
                    "dueDate",
                    "2027-04-01")));
    String assignmentId = fx.read(assigned).get("assignments").get(0).get("id").asString();

    HttpResponse<String> completed =
        assigneeClient.post(
            "/api/v1/correspondence/incoming/"
                + letterId
                + "/assignments/"
                + assignmentId
                + "/complete",
            fx.write(Map.of("resultNote", "Đã gửi phản hồi")));
    assertThat(completed.statusCode()).as(completed.body()).isEqualTo(200);
    JsonNode detail = fx.read(completed);
    assertThat(detail.get("status").asString()).isEqualTo("COMPLETED");
    assertThat(detail.get("assignments").get(0).get("status").asString()).isEqualTo("COMPLETED");
    assertThat(detail.get("assignments").get(0).get("resultNote").asString())
        .isEqualTo("Đã gửi phản hồi");

    // Once COMPLETED, updates are locked (409 COR_INVALID_STATE)
    HttpResponse<String> lockedEdit =
        hrClient.put(
            "/api/v1/correspondence/incoming/" + letterId,
            fx.write(
                Map.of(
                    "originalNumber",
                    "55/CV",
                    "documentDate",
                    "2027-03-10",
                    "receivedDate",
                    "2027-03-11",
                    "sender",
                    "Sở",
                    "subject",
                    "Thử sửa sau hoàn thành",
                    "version",
                    detail.get("version").asLong())));
    assertThat(lockedEdit.statusCode()).isEqualTo(409);
    assertThat(fx.read(lockedEdit).get("code").asString()).isEqualTo("COR_INVALID_STATE");

    // Download scan attachment
    HttpResponse<byte[]> downloaded =
        assigneeClient.getBytes(
            "/api/v1/correspondence/letters/" + letterId + "/attachments/" + scanId);
    assertThat(downloaded.statusCode()).isEqualTo(200);
    assertThat(downloaded.body()).isEqualTo(PDF_BYTES);
  }

  @Test
  void enforcesPermissionsScopeAndTenantIsolation() {
    String registerId = createRegister(companyId, "INCOMING", "Sổ đến", "CVD", 2027, true);
    String scanId = uploadScan(hrClient, companyId);
    JsonNode letter = registerSampleIncoming(registerId, "88/CV", "Công văn bảo mật", scanId);
    String letterId = letter.get("id").asString();

    HttpResponse<String> assigned =
        managerClient.post(
            "/api/v1/correspondence/incoming/" + letterId + "/assign",
            fx.write(
                Map.of(
                    "assigneeEmployeeId",
                    staffX.id(),
                    "instruction",
                    "Chỉ X xử lý",
                    "dueDate",
                    "2027-05-01")));
    final String assignmentId = fx.read(assigned).get("assignments").get(0).get("id").asString();

    // 401 unauthenticated
    try (ApiClient anon = new ApiClient(port)) {
      assertThat(anon.get("/api/v1/correspondence/incoming/" + letterId).statusCode())
          .isEqualTo(401);
    }

    // 403 Employee Y (not assigned) cannot register, assign, view X's letter, or complete turn
    assertThat(
            otherClient
                .post(
                    "/api/v1/companies/" + companyId + "/correspondence/incoming",
                    fx.write(
                        Map.of(
                            "registerId",
                            registerId,
                            "originalNumber",
                            "1/CV",
                            "documentDate",
                            "2027-03-10",
                            "receivedDate",
                            "2027-03-11",
                            "sender",
                            "Sở",
                            "subject",
                            "Forbidden")))
                .statusCode())
        .isEqualTo(403);
    assertThat(otherClient.get("/api/v1/correspondence/incoming/" + letterId).statusCode())
        .isEqualTo(403);
    assertThat(
            fx.read(otherClient.get("/api/v1/companies/" + companyId + "/correspondence/incoming"))
                .get("content"))
        .isEmpty();
    assertThat(
            otherClient
                .post(
                    "/api/v1/correspondence/incoming/"
                        + letterId
                        + "/assignments/"
                        + assignmentId
                        + "/complete",
                    "{}")
                .statusCode())
        .isEqualTo(403);

    // 403 Unit-A manager cannot assign to Unit-B employee
    assertThat(
            managerClient
                .post(
                    "/api/v1/correspondence/incoming/" + letterId + "/assign",
                    fx.write(
                        Map.of(
                            "assigneeEmployeeId",
                            otherUnitStaff.id(),
                            "instruction",
                            "Ngoài phạm vi đơn vị",
                            "dueDate",
                            "2027-05-01")))
                .statusCode())
        .isEqualTo(403);

    // 404 cross-company RLS isolation
    String companyB = fx.newCompany("CIB");
    ApiClient hrB = fx.userWithRole(companyB, "HR");
    assertThat(hrB.get("/api/v1/correspondence/incoming/" + letterId).statusCode()).isEqualTo(404);
    assertThat(
            hrB.get("/api/v1/correspondence/letters/" + letterId + "/attachments/" + scanId)
                .statusCode())
        .isEqualTo(404);
    assertThat(hrB.get("/api/v1/companies/" + companyId + "/correspondence/registers").statusCode())
        .isEqualTo(404);
  }

  private String createRegister(
      String targetCompanyId,
      String direction,
      String name,
      String code,
      int year,
      boolean isDefault) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("direction", direction);
    body.put("name", name);
    body.put("code", code);
    body.put("year", year);
    body.put("isDefault", isDefault);
    HttpResponse<String> res =
        hrClient.post(
            "/api/v1/companies/" + targetCompanyId + "/correspondence/registers", fx.write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res).get("id").asString();
  }

  private String uploadScan(ApiClient client, String targetCompanyId) {
    HttpResponse<String> res =
        client.postMultipart(
            "/api/v1/companies/" + targetCompanyId + "/correspondence/attachments?kind=SCAN",
            "file",
            "scan.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res).get("id").asString();
  }

  private JsonNode registerSampleIncoming(
      String registerId, String originalNumber, String subject) {
    return registerSampleIncoming(registerId, originalNumber, subject, null);
  }

  private JsonNode registerSampleIncoming(
      String registerId, String originalNumber, String subject, String scanAttachmentId) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("registerId", registerId);
    body.put("originalNumber", originalNumber);
    body.put("documentDate", "2027-03-10");
    body.put("receivedDate", "2027-03-11");
    body.put("sender", "Sở Xây dựng");
    body.put("subject", subject);
    if (scanAttachmentId != null) {
      body.put("scanAttachmentId", scanAttachmentId);
    }
    HttpResponse<String> res =
        hrClient.post(
            "/api/v1/companies/" + companyId + "/correspondence/incoming", fx.write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res);
  }

  private static int countKind(JsonNode notificationsPage, String kind) {
    int count = 0;
    for (JsonNode item : notificationsPage.get("content")) {
      if (kind.equals(item.get("kind").asString())) {
        count++;
      }
    }
    return count;
  }
}
