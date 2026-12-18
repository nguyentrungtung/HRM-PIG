package vn.hrmpig.correspondence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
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
 * US-43 / UC-26 / BR-35 / BR-10 (TASK-071): outgoing correspondence draft, workflow approval
 * numbering, concurrency safety ({@code SELECT ... FOR UPDATE}), rejection/resubmission, and
 * signed-scan publishing.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class CorrespondenceOutgoingIntegrationTest extends IntegrationTestSupport {

  private static final AtomicLong SEQ = new AtomicLong(911_000_000_000L);
  private static final byte[] PDF_BYTES =
      "%PDF-1.4\n1 0 obj\n<<>>\nendobj\n".getBytes(StandardCharsets.US_ASCII);

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private final Map<String, byte[]> fakeBucket = new ConcurrentHashMap<>();
  private WorkflowNotificationFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private ApiClient hrClient;
  private Person manager;
  private ApiClient managerClient;
  private Person staff;
  private ApiClient staffClient;
  private Person otherStaff;
  private ApiClient otherStaffClient;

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
            port, json, accounts, passwordEncoder, organization.groupId(), owner, SEQ, "corout");
    companyId = fx.newCompany("CO");
    String unitId = fx.newUnit(companyId, "Phòng Tổng hợp");

    hrClient = fx.userWithRole(companyId, "HR");
    manager =
        fx.newUnitScopedPerson(
            companyId, unitId, "Nguyễn Trưởng Phòng", fx.roleId(companyId, "Quản lý"));
    managerClient = fx.login(manager.email());
    String clerkRole = "Nhân viên văn thư";
    fx.createSelfRole(
        companyId,
        clerkRole,
        List.of(
            Map.of("feature", "CORRESPONDENCE", "action", "VIEW"),
            Map.of("feature", "CORRESPONDENCE", "action", "CREATE"),
            Map.of("feature", "REQUESTS", "action", "VIEW"),
            Map.of("feature", "REQUESTS", "action", "CREATE")));
    staff = fx.newPerson(companyId, unitId, "Trần Soạn Thảo", clerkRole, manager.id());
    staffClient = fx.login(staff.email());
    otherStaff = fx.newPerson(companyId, unitId, "Lê Đồng Nghiệp", clerkRole, manager.id());
    otherStaffClient = fx.login(otherStaff.email());
  }

  @AfterEach
  void tearDown() {
    fx.close();
  }

  @Test
  void assignsOutgoingNumberWhenWorkflowApproved() {
    String registerId = createOutgoingRegister(companyId, "Sổ công văn đi 2027", null, 2027);
    owner.update("update cor_register set current_number = 41 where id = ?::uuid", registerId);

    JsonNode draft = createDraft(staffClient, registerId, "Công văn trả lời", "Sở Tài chính");
    assertThat(draft.get("status").asString()).isEqualTo("DRAFT");
    assertThat(draft.get("number").isNull()).isTrue();
    String letterId = draft.get("id").asString();

    HttpResponse<String> submitted =
        staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}");
    assertThat(submitted.statusCode()).as(submitted.body()).isEqualTo(200);
    JsonNode pending = fx.read(submitted);
    assertThat(pending.get("status").asString()).isEqualTo("PENDING_APPROVAL");
    assertThat(pending.get("approvalSteps")).hasSize(1);
    String requestId = pending.get("workflowRequestId").asString();

    HttpResponse<String> approved =
        managerClient.post("/api/v1/requests/" + requestId + "/approve", "{\"note\":\"Đồng ý\"}");
    assertThat(approved.statusCode()).as(approved.body()).isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId));
          assertThat(detail.get("status").asString()).isEqualTo("NUMBERED");
          assertThat(detail.get("number").asInt()).isEqualTo(42);
          assertThat(detail.get("year").asInt()).isEqualTo(2027);
          assertThat(detail.get("formattedNumber").asString()).isEqualTo("42/2027");
        });

    Integer regCurrent =
        owner.queryForObject(
            "select current_number from cor_register where id = ?::uuid",
            Integer.class,
            registerId);
    assertThat(regCurrent).isEqualTo(42);

    // HR publishes numbered letter with signed scan
    String scanId = uploadScan(hrClient, companyId);
    HttpResponse<String> published =
        hrClient.post(
            "/api/v1/correspondence/outgoing/" + letterId + "/publish",
            fx.write(Map.of("scanAttachmentId", scanId)));
    assertThat(published.statusCode()).as(published.body()).isEqualTo(200);
    JsonNode pubDetail = fx.read(published);
    assertThat(pubDetail.get("status").asString()).isEqualTo("PUBLISHED");
    assertThat(pubDetail.get("scanAttachmentId").asString()).isEqualTo(scanId);
  }

  @Test
  void assignsConsecutiveNumbersWithoutCollisionUnderConcurrency() throws Exception {
    String registerId = createOutgoingRegister(companyId, "Sổ đi đồng thời", "CVĐ", 2027);
    owner.update("update cor_register set current_number = 41 where id = ?::uuid", registerId);

    JsonNode draftA = createDraft(staffClient, registerId, "Công văn A", "Đối tác A");
    JsonNode draftB = createDraft(staffClient, registerId, "Công văn B", "Đối tác B");
    String idA = draftA.get("id").asString();
    String idB = draftB.get("id").asString();

    String reqA =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + idA + "/submit", "{}"))
            .get("workflowRequestId")
            .asString();
    String reqB =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + idB + "/submit", "{}"))
            .get("workflowRequestId")
            .asString();

    CountDownLatch ready = new CountDownLatch(2);
    CountDownLatch go = new CountDownLatch(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      List<Future<Integer>> results = new ArrayList<>();
      for (String reqId : List.of(reqA, reqB)) {
        results.add(
            pool.submit(() -> {
              try (ApiClient approver =
                  new ApiClient(port)
                      .login(manager.email(), WorkflowNotificationFixture.PASSWORD)) {
                ready.countDown();
                go.await();
                return approver
                    .post("/api/v1/requests/" + reqId + "/approve", "{\"note\":\"OK\"}")
                    .statusCode();
              }
            }));
      }
      ready.await();
      go.countDown();
      for (Future<Integer> f : results) {
        assertThat(f.get()).isEqualTo(200);
      }
    } finally {
      pool.shutdownNow();
    }

    await()
        .atMost(Duration.ofSeconds(15))
        .untilAsserted(() -> {
          JsonNode a = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + idA));
          JsonNode b = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + idB));
          assertThat(a.get("status").asString()).isEqualTo("NUMBERED");
          assertThat(b.get("status").asString()).isEqualTo("NUMBERED");
          assertThat(Set.of(a.get("number").asInt(), b.get("number").asInt()))
              .containsExactlyInAnyOrder(42, 43);
        });

    Integer regCurrent =
        owner.queryForObject(
            "select current_number from cor_register where id = ?::uuid",
            Integer.class,
            registerId);
    assertThat(regCurrent).isEqualTo(43);
  }

  @Test
  void returnsDraftToEditableWithoutNumberOnRejection() {
    String registerId = createOutgoingRegister(companyId, "Sổ đi từ chối", "CVĐ", 2027);
    owner.update("update cor_register set current_number = 41 where id = ?::uuid", registerId);

    JsonNode draft = createDraft(staffClient, registerId, "Công văn cần duyệt", "Đối tác");
    String letterId = draft.get("id").asString();
    String requestId =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}"))
            .get("workflowRequestId")
            .asString();

    HttpResponse<String> rejected =
        managerClient.post(
            "/api/v1/requests/" + requestId + "/reject", "{\"reason\":\"Sai thể thức\"}");
    assertThat(rejected.statusCode()).as(rejected.body()).isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId));
          assertThat(detail.get("status").asString()).isEqualTo("DRAFT");
          assertThat(detail.get("number").isNull()).isTrue();
          assertThat(detail.get("lastRejectionReason").asString()).isEqualTo("Sai thể thức");
        });

    Integer regCurrent =
        owner.queryForObject(
            "select current_number from cor_register where id = ?::uuid",
            Integer.class,
            registerId);
    assertThat(regCurrent).isEqualTo(41);
  }

  @Test
  void resubmitsRejectedDraftOnSameLetterRecord() {
    String registerId = createOutgoingRegister(companyId, "Sổ đi trình lại", "CVĐ", 2027);
    owner.update("update cor_register set current_number = 41 where id = ?::uuid", registerId);

    JsonNode draft = createDraft(staffClient, registerId, "Bản đầu", "Đối tác");
    String letterId = draft.get("id").asString();
    String firstReqId =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}"))
            .get("workflowRequestId")
            .asString();
    assertThat(
            managerClient
                .post("/api/v1/requests/" + firstReqId + "/reject", "{\"reason\":\"Sai thể thức\"}")
                .statusCode())
        .isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId));
          assertThat(detail.get("status").asString()).isEqualTo("DRAFT");
        });

    JsonNode returned = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId));
    long version = returned.get("version").asLong();
    HttpResponse<String> edited =
        staffClient.put(
            "/api/v1/correspondence/outgoing/" + letterId,
            fx.write(
                Map.of(
                    "subject",
                    "Bản đã sửa đúng thể thức",
                    "recipient",
                    "Đối tác",
                    "version",
                    version)));
    assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);

    HttpResponse<String> resubmitted =
        staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}");
    assertThat(resubmitted.statusCode()).as(resubmitted.body()).isEqualTo(200);
    String secondReqId = fx.read(resubmitted).get("workflowRequestId").asString();
    assertThat(secondReqId).isNotEqualTo(firstReqId);

    assertThat(
            managerClient
                .post("/api/v1/requests/" + secondReqId + "/approve", "{\"note\":\"Đạt\"}")
                .statusCode())
        .isEqualTo(200);

    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() -> {
          JsonNode detail = fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId));
          assertThat(detail.get("id").asString()).isEqualTo(letterId);
          assertThat(detail.get("status").asString()).isEqualTo("NUMBERED");
          assertThat(detail.get("number").asInt()).isEqualTo(42);
          assertThat(detail.get("formattedNumber").asString()).isEqualTo("42/2027/CVĐ");
        });
  }

  @Test
  void rejectsInvalidTransitionsAndStaleEdits() {
    String inReg = createRegister(companyId, "INCOMING", "Sổ đến", null, 2027);
    String outReg = createOutgoingRegister(companyId, "Sổ đi", "CVĐ", 2027);

    // Direction mismatch
    HttpResponse<String> mismatch =
        staffClient.post(
            "/api/v1/companies/" + companyId + "/correspondence/outgoing",
            fx.write(Map.of("registerId", inReg, "subject", "Sai sổ", "recipient", "Đối tác")));
    assertThat(mismatch.statusCode()).isEqualTo(422);
    assertThat(fx.read(mismatch).get("code").asString())
        .isEqualTo("COR_REGISTER_DIRECTION_MISMATCH");

    JsonNode draft = createDraft(staffClient, outReg, "Dự thảo kiểm thử", "Đối tác");
    String letterId = draft.get("id").asString();
    long draftVer = draft.get("version").asLong();

    // Another employee cannot edit or submit
    assertThat(
            otherStaffClient
                .put(
                    "/api/v1/correspondence/outgoing/" + letterId,
                    fx.write(
                        Map.of("subject", "Sửa trộm", "recipient", "Đối tác", "version", draftVer)))
                .statusCode())
        .isEqualTo(403);

    // Publish while DRAFT -> 409 COR_INVALID_STATE
    HttpResponse<String> publishDraft =
        hrClient.post("/api/v1/correspondence/outgoing/" + letterId + "/publish", "{}");
    assertThat(publishDraft.statusCode()).isEqualTo(409);
    assertThat(fx.read(publishDraft).get("code").asString()).isEqualTo("COR_INVALID_STATE");

    // Submit without configured approval route -> 422 COR_APPROVAL_ROUTE_NOT_CONFIGURED
    owner.update(
        "delete from wf_route_step where request_type_id in"
            + " (select id from wf_request_type where company_id = ?::uuid"
            + " and template_code = 'OUTGOING_LETTER')",
        companyId);
    HttpResponse<String> noRoute =
        staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}");
    assertThat(noRoute.statusCode()).isEqualTo(422);
    assertThat(fx.read(noRoute).get("code").asString())
        .isEqualTo("COR_APPROVAL_ROUTE_NOT_CONFIGURED");

    // Restore 1 step, submit, verify edit while PENDING_APPROVAL -> 409, cancel withdraws to DRAFT
    owner.update(
        "insert into wf_route_step (request_type_id, position, approver_kind)"
            + " select id, 0, 'DIRECT_MANAGER' from wf_request_type"
            + " where company_id = ?::uuid and template_code = 'OUTGOING_LETTER'",
        companyId);
    JsonNode pending =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}"));
    assertThat(pending.get("status").asString()).isEqualTo("PENDING_APPROVAL");

    HttpResponse<String> editPending =
        staffClient.put(
            "/api/v1/correspondence/outgoing/" + letterId,
            fx.write(
                Map.of(
                    "subject",
                    "Sửa khi đang duyệt",
                    "recipient",
                    "Đối tác",
                    "version",
                    pending.get("version").asLong())));
    assertThat(editPending.statusCode()).isEqualTo(409);
    assertThat(fx.read(editPending).get("code").asString()).isEqualTo("COR_INVALID_STATE");

    // Withdraw back to DRAFT, resubmit, approve -> NUMBERED, publish without scan -> 422
    JsonNode withdrawn =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/cancel", "{}"));
    assertThat(withdrawn.get("status").asString()).isEqualTo("DRAFT");

    String reqId =
        fx.read(staffClient.post("/api/v1/correspondence/outgoing/" + letterId + "/submit", "{}"))
            .get("workflowRequestId")
            .asString();
    assertThat(
            managerClient
                .post("/api/v1/requests/" + reqId + "/approve", "{\"note\":\"OK\"}")
                .statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(10))
        .untilAsserted(() ->
            assertThat(
                    fx.read(staffClient.get("/api/v1/correspondence/outgoing/" + letterId))
                        .get("status")
                        .asString())
                .isEqualTo("NUMBERED"));

    // Employee cannot publish (403)
    assertThat(
            staffClient
                .post("/api/v1/correspondence/outgoing/" + letterId + "/publish", "{}")
                .statusCode())
        .isEqualTo(403);

    // HR publish without scan -> 422 COR_SCAN_REQUIRED
    HttpResponse<String> missingScan =
        hrClient.post("/api/v1/correspondence/outgoing/" + letterId + "/publish", "{}");
    assertThat(missingScan.statusCode()).isEqualTo(422);
    assertThat(fx.read(missingScan).get("code").asString()).isEqualTo("COR_SCAN_REQUIRED");

    // HR publish with scan -> PUBLISHED, then edit -> 409
    String scanId = uploadScan(hrClient, companyId);
    JsonNode published =
        fx.read(
            hrClient.post(
                "/api/v1/correspondence/outgoing/" + letterId + "/publish",
                fx.write(Map.of("scanAttachmentId", scanId))));
    assertThat(published.get("status").asString()).isEqualTo("PUBLISHED");

    HttpResponse<String> editPublished =
        hrClient.put(
            "/api/v1/correspondence/outgoing/" + letterId,
            fx.write(
                Map.of(
                    "subject",
                    "Sửa sau phát hành",
                    "recipient",
                    "Đối tác",
                    "version",
                    published.get("version").asLong())));
    assertThat(editPublished.statusCode()).isEqualTo(409);

    // Stale edit on a fresh draft -> 409 COMMON_CONFLICT
    JsonNode freshDraft = createDraft(staffClient, outReg, "Bản 2", "Đối tác 2");
    String freshId = freshDraft.get("id").asString();
    long freshVer = freshDraft.get("version").asLong();
    assertThat(
            staffClient
                .put(
                    "/api/v1/correspondence/outgoing/" + freshId,
                    fx.write(
                        Map.of(
                            "subject",
                            "Cập nhật 1",
                            "recipient",
                            "Đối tác 2",
                            "version",
                            freshVer)))
                .statusCode())
        .isEqualTo(200);
    assertThat(
            staffClient
                .put(
                    "/api/v1/correspondence/outgoing/" + freshId,
                    fx.write(
                        Map.of(
                            "subject",
                            "Cập nhật cũ",
                            "recipient",
                            "Đối tác 2",
                            "version",
                            freshVer)))
                .statusCode())
        .isEqualTo(409);
  }

  private String createRegister(
      String targetCompanyId, String direction, String name, String code, int year) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("direction", direction);
    body.put("name", name);
    body.put("code", code);
    body.put("year", year);
    body.put("isDefault", true);
    HttpResponse<String> res =
        hrClient.post(
            "/api/v1/companies/" + targetCompanyId + "/correspondence/registers", fx.write(body));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res).get("id").asString();
  }

  private String createOutgoingRegister(
      String targetCompanyId, String name, String code, int year) {
    return createRegister(targetCompanyId, "OUTGOING", name, code, year);
  }

  private JsonNode createDraft(
      ApiClient client, String registerId, String subject, String recipient) {
    HttpResponse<String> res =
        client.post(
            "/api/v1/companies/" + companyId + "/correspondence/outgoing",
            fx.write(
                Map.of(
                    "registerId", registerId,
                    "subject", subject,
                    "recipient", recipient)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res);
  }

  private String uploadScan(ApiClient client, String targetCompanyId) {
    HttpResponse<String> res =
        client.postMultipart(
            "/api/v1/companies/" + targetCompanyId + "/correspondence/attachments?kind=SCAN",
            "file",
            "signed.pdf",
            "application/pdf",
            PDF_BYTES);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return fx.read(res).get("id").asString();
  }
}
