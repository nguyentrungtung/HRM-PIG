package vn.hrmpig.advance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.document.internal.service.DocumentErrorCode;
import vn.hrmpig.document.internal.service.FileStoragePort;
import vn.hrmpig.document.internal.service.VirusScannerPort;
import vn.hrmpig.identity.internal.entity.Account;
import vn.hrmpig.identity.internal.entity.AccountStatus;
import vn.hrmpig.identity.internal.repository.AccountRepository;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.IntegrationTestSupport;

/** US-54, US-55 (TASK-061): purchasing advances, approval, disbursement, settlement, assets. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AdvanceIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "advance-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(980_000_000_000L);
  private static final byte[] PNG_BYTES = {
    (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'
  };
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
  private final List<ApiClient> clients = new ArrayList<>();
  private ApiClient admin;
  private UUID groupId;
  private String companyId;
  private String unitId;
  private String hrEmail;
  private ApiClient hr;
  private Person manager;
  private ApiClient managerClient;
  private Person staff;
  private ApiClient staffClient;

  @BeforeEach
  void setUp() {
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(scanner).scan(anyString(), any());
    doNothing().when(mail).send(any(SimpleMailMessage.class));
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
    when(storage.open(anyString(), anyString()))
        .thenAnswer(inv ->
            new java.io.ByteArrayInputStream(
                fakeBucket.getOrDefault(inv.getArgument(1), new byte[0])));

    groupId = organization.groupId();
    String adminEmail = "adv-admin-" + SEQ.incrementAndGet() + "@hrm.test";
    Account adminAccount =
        new Account(adminEmail, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE);
    adminAccount.grantSystemAdmin();
    accounts.saveAndFlush(adminAccount);
    admin = login(adminEmail);

    companyId = createCompany();
    unitId = createUnit(companyId, "Phòng Hành chính");
    hrEmail = createUserWithRole(companyId, "HR");
    hr = login(hrEmail);
    manager = createPerson(companyId, unitId, "Nguyễn Quản Lý", "Quản lý", null);
    managerClient = login(manager.email());
    staff = createPerson(companyId, unitId, "Trần Hành Chính", "Nhân viên", manager.employeeId());
    staffClient = login(staff.email());
  }

  @AfterEach
  void tearDown() {
    for (ApiClient c : clients) {
      c.close();
    }
    clients.clear();
  }

  // ------------------------------------------------------------------------------- AC1, AC2, AC8

  @Test
  void approvesDisbursesAndSettlesWithRefundAndEmails() {
    clearInvocations(mail);
    HttpResponse<String> created =
        staffClient.post(
            "/api/v1/companies/" + companyId + "/advances",
            write(
                Map.of(
                    "requestedAmount", 2_000_000L,
                    "category", "STATIONERY",
                    "purpose", "Mua giấy in quý 1")));
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode adv = read(created);
    String advId = adv.get("id").asString();
    String reqId = adv.get("workflowRequestId").asString();
    assertThat(adv.get("code").asString()).startsWith("TU-");
    assertThat(adv.get("status").asString()).isEqualTo("PENDING_APPROVAL");

    // AC1: manager approves -> PENDING_DISBURSEMENT + HR email
    assertThat(managerClient.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          JsonNode afterApprove = read(hr.get("/api/v1/advances/" + advId));
          assertThat(afterApprove.get("status").asString()).isEqualTo("PENDING_DISBURSEMENT");
          verify(mail, atLeastOnce())
              .send(
                  org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(m ->
                      m.getTo() != null
                          && List.of(m.getTo()).contains(hrEmail)
                          && m.getSubject() != null
                          && m.getSubject().contains("cần chi")));
        });

    // AC2: HR disburses -> DISBURSED, settlementDueDate = +15 days + submitter email
    clearInvocations(mail);
    HttpResponse<String> disbursed =
        hr.post(
            "/api/v1/advances/" + advId + "/disburse",
            write(
                Map.of(
                    "amount", 2_000_000L,
                    "disbursedDate", "2026-01-05",
                    "method", "BANK_TRANSFER")));
    assertThat(disbursed.statusCode()).as(disbursed.body()).isEqualTo(200);
    JsonNode afterDisburse = read(disbursed);
    assertThat(afterDisburse.get("status").asString()).isEqualTo("DISBURSED");
    assertThat(afterDisburse.get("settlementDueDate").asString()).isEqualTo("2026-01-20");
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            verify(mail, atLeastOnce())
                .send(
                    org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(m ->
                        m.getTo() != null
                            && List.of(m.getTo()).contains(staff.email())
                            && m.getSubject() != null
                            && m.getSubject().contains("đã chi"))));

    // AC7: upload receipts and submit settlement 1.2M + 650k -> difference = +150k
    String receipt1 = uploadReceipt(staffClient, advId, "hd1.png", PNG_BYTES);
    String receipt2 = uploadReceipt(staffClient, advId, "hd2.pdf", PDF_BYTES);
    assertThat(staffClient.get("/api/v1/advances/" + advId + "/receipts/" + receipt1).statusCode())
        .isEqualTo(200);

    HttpResponse<String> settledSubmit =
        staffClient.put(
            "/api/v1/advances/" + advId + "/settlement",
            write(
                Map.of(
                    "lines",
                    List.of(
                        Map.of(
                            "description",
                            "Giấy A4",
                            "purchaseDate",
                            "2026-01-06",
                            "amount",
                            1_200_000L,
                            "receiptAttachmentId",
                            receipt1),
                        Map.of(
                            "description",
                            "Mực in",
                            "purchaseDate",
                            "2026-01-06",
                            "amount",
                            650_000L,
                            "receiptAttachmentId",
                            receipt2)))));
    assertThat(settledSubmit.statusCode()).as(settledSubmit.body()).isEqualTo(200);
    JsonNode afterSubmit = read(settledSubmit);
    assertThat(afterSubmit.get("status").asString()).isEqualTo("PENDING_CONFIRMATION");
    assertThat(afterSubmit.get("totalSpent").asLong()).isEqualTo(1_850_000L);
    assertThat(afterSubmit.get("differenceAmount").asLong()).isEqualTo(150_000L);

    // AC8: HR confirms refund -> SETTLED and locked
    clearInvocations(mail);
    HttpResponse<String> confirmed =
        hr.post(
            "/api/v1/advances/" + advId + "/settlement/confirm",
            write(Map.of("method", "CASH", "note", "Đã nhận lại 150.000 đ")));
    assertThat(confirmed.statusCode()).as(confirmed.body()).isEqualTo(200);
    assertThat(read(confirmed).get("status").asString()).isEqualTo("SETTLED");

    HttpResponse<String> editAfterSettle =
        staffClient.put(
            "/api/v1/advances/" + advId + "/settlement",
            write(
                Map.of(
                    "lines",
                    List.of(
                        Map.of(
                            "description",
                            "Sửa",
                            "purchaseDate",
                            "2026-01-06",
                            "amount",
                            1_000_000L,
                            "receiptAttachmentId",
                            receipt1)))));
    assertThat(editAfterSettle.statusCode()).isEqualTo(409);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            verify(mail, atLeastOnce())
                .send(
                    org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(
                        m -> m.getTo() != null && List.of(m.getTo()).contains(staff.email()))));
  }

  // ------------------------------------------------------------------------------- AC3, AC4, AC10

  @Test
  void validatesSubmitRejectsCancelAfterDisburseAndLineWithoutReceiptOrReason() {
    // AC3
    assertThat(
            staffClient
                .post(
                    "/api/v1/companies/" + companyId + "/advances",
                    write(
                        Map.of(
                            "requestedAmount", 0,
                            "category", "STATIONERY",
                            "purpose", "Mua giấy")))
                .statusCode())
        .isEqualTo(400);
    assertThat(
            staffClient
                .post(
                    "/api/v1/companies/" + companyId + "/advances",
                    write(
                        Map.of(
                            "requestedAmount", 500_000L,
                            "category", "STATIONERY",
                            "purpose", "   ")))
                .statusCode())
        .isEqualTo(400);

    // AC4: cancel before disbursement works, after disbursement -> 409
    String cancellableId = submitAndApprove(1_000_000L, "Mua văn phòng phẩm");
    assertThat(staffClient.post("/api/v1/advances/" + cancellableId + "/cancel", "{}").statusCode())
        .isEqualTo(200);

    String disbursedId = submitAndApprove(2_000_000L, "Mua đồ sinh hoạt");
    assertThat(
            hr.post(
                    "/api/v1/advances/" + disbursedId + "/disburse",
                    write(
                        Map.of(
                            "amount", 2_000_000L,
                            "disbursedDate", "2026-01-05",
                            "method", "CASH")))
                .statusCode())
        .isEqualTo(200);

    HttpResponse<String> cancelAfterDisburse =
        staffClient.post("/api/v1/advances/" + disbursedId + "/cancel", "{}");
    assertThat(cancelAfterDisburse.statusCode()).isEqualTo(409);
    assertThat(cancelAfterDisburse.body()).contains("ADVANCE_CANNOT_CANCEL");

    // AC10: missing both receipt and reason -> 422
    HttpResponse<String> badSettlement =
        staffClient.put(
            "/api/v1/advances/" + disbursedId + "/settlement",
            write(
                Map.of(
                    "lines",
                    List.of(
                        Map.of(
                            "description", "Nước uống",
                            "purchaseDate", "2026-01-06",
                            "amount", 200_000L)))));
    assertThat(badSettlement.statusCode()).isEqualTo(422);
    assertThat(badSettlement.body()).contains("ADVANCE_RECEIPT_OR_REASON_REQUIRED");
  }

  // ------------------------------------------------------------------------------- AC5, AC6

  @Test
  void routesByAmountConditionAndRecordsRejectionReason() {
    Person director = createPerson(companyId, unitId, "Lê Giám Đốc", "Nhân viên", null);
    final ApiClient directorClient = login(director.email());

    // Configure ADVANCE_PURCHASE: step 1 DIRECT_MANAGER, step 2 EMPLOYEE(director) if amount >
    // 5_000_000
    JsonNode types = read(hr.get("/api/v1/companies/" + companyId + "/request-types"));
    JsonNode advType = null;
    for (JsonNode t : types) {
      if ("ADVANCE_PURCHASE".equals(t.get("templateCode").asString())) {
        advType = t;
      }
    }
    assertThat(advType).isNotNull();
    String amountFieldId = null;
    for (JsonNode f : advType.get("fields")) {
      if (f.get("label").asString().contains("Số tiền")) {
        amountFieldId = f.get("id").asString();
      }
    }
    assertThat(amountFieldId).isNotNull();

    Map<String, Object> updateType = new LinkedHashMap<>();
    updateType.put("name", advType.get("name").asString());
    updateType.put("description", null);
    updateType.put("fields", json.convertValue(advType.get("fields"), List.class));
    updateType.put(
        "steps",
        List.of(
            Map.of("approverKind", "DIRECT_MANAGER"),
            Map.of(
                "approverKind",
                "EMPLOYEE",
                "approverEmployeeId",
                director.employeeId(),
                "condition",
                Map.of("fieldId", amountFieldId, "operator", "GT", "value", "5000000"))));
    updateType.put("version", advType.get("version").asLong());
    assertThat(
            hr.put("/api/v1/request-types/" + advType.get("id").asString(), write(updateType))
                .statusCode())
        .isEqualTo(200);

    // AC5: 8M requires director after manager
    JsonNode bigAdv =
        read(
            staffClient.post(
                "/api/v1/companies/" + companyId + "/advances",
                write(
                    Map.of(
                        "requestedAmount", 8_000_000L,
                        "category", "EQUIPMENT",
                        "purpose", "Mua máy in"))));
    String bigId = bigAdv.get("id").asString();
    String bigReqId = bigAdv.get("workflowRequestId").asString();
    assertThat(bigAdv.get("steps")).hasSize(2);
    assertThat(managerClient.post("/api/v1/requests/" + bigReqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    assertThat(read(staffClient.get("/api/v1/advances/" + bigId)).get("status").asString())
        .isEqualTo("PENDING_APPROVAL");
    assertThat(directorClient.post("/api/v1/requests/" + bigReqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(read(staffClient.get("/api/v1/advances/" + bigId)).get("status").asString())
                .isEqualTo("PENDING_DISBURSEMENT"));

    // AC6: reject records reason
    JsonNode rejAdv =
        read(
            staffClient.post(
                "/api/v1/companies/" + companyId + "/advances",
                write(
                    Map.of(
                        "requestedAmount", 3_000_000L,
                        "category", "OTHER",
                        "purpose", "Mua sắm khác"))));
    String rejId = rejAdv.get("id").asString();
    String rejReqId = rejAdv.get("workflowRequestId").asString();
    assertThat(
            managerClient
                .post(
                    "/api/v1/requests/" + rejReqId + "/reject",
                    write(Map.of("reason", "Chưa đúng đợt")))
                .statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() -> {
          JsonNode detail = read(staffClient.get("/api/v1/advances/" + rejId));
          assertThat(detail.get("status").asString()).isEqualTo("REJECTED");
          assertThat(detail.get("rejectionReason").asString()).isEqualTo("Chưa đúng đợt");
        });
  }

  // ------------------------------------------------------------------------------- AC9, AC11,
  // AC12, AC13, AC14

  @Test
  void handlesReturnTopUpAssetCreationOverdueAndAccessControl() {
    String advId = submitAndApprove(2_000_000L, "Mua máy in");
    assertThat(
            hr.post(
                    "/api/v1/advances/" + advId + "/disburse",
                    write(
                        Map.of(
                            "amount", 2_000_000L,
                            "disbursedDate", "2020-01-01",
                            "method", "BANK_TRANSFER")))
                .statusCode())
        .isEqualTo(200);

    // AC13: unsettled list shows overdue = true
    JsonNode unsettled =
        read(
            hr.get(
                "/api/v1/companies/"
                    + companyId
                    + "/advances?unsettledOnly=true&submitterEmployeeId="
                    + staff.employeeId()));
    assertThat(unsettled.get("content")).hasSize(1);
    assertThat(unsettled.get("content").get(0).get("overdue").asBoolean()).isTrue();

    // Unsettled summary warns without blocking new request
    JsonNode summary =
        read(staffClient.get("/api/v1/companies/" + companyId + "/advances/unsettled-summary"));
    assertThat(summary.get("count").asInt()).isEqualTo(1);

    // Submit settlement with reason, HR returns (AC11), resubmit 2.3M (top-up 300k), create asset
    // (AC12)
    assertThat(
            staffClient
                .put(
                    "/api/v1/advances/" + advId + "/settlement",
                    write(
                        Map.of(
                            "lines",
                            List.of(
                                Map.of(
                                    "description", "Máy in Canon LBP 2900",
                                    "purchaseDate", "2026-01-06",
                                    "amount", 2_300_000L,
                                    "noReceiptReason", "Chờ lấy hoá đơn đỏ")))))
                .statusCode())
        .isEqualTo(200);

    clearInvocations(mail);
    HttpResponse<String> returned =
        hr.post(
            "/api/v1/advances/" + advId + "/settlement/return",
            write(Map.of("reason", "Thiếu hoá đơn đỏ")));
    assertThat(returned.statusCode()).isEqualTo(200);
    assertThat(read(returned).get("status").asString()).isEqualTo("DISBURSED");
    assertThat(read(returned).get("returnReason").asString()).isEqualTo("Thiếu hoá đơn đỏ");
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            verify(mail, atLeastOnce())
                .send(
                    org.mockito.ArgumentMatchers.<SimpleMailMessage>argThat(
                        m -> m.getTo() != null && List.of(m.getTo()).contains(staff.email()))));

    String receipt = uploadReceipt(staffClient, advId, "canon.png", PNG_BYTES);
    JsonNode resubmitted =
        read(
            staffClient.put(
                "/api/v1/advances/" + advId + "/settlement",
                write(
                    Map.of(
                        "lines",
                        List.of(
                            Map.of(
                                "description",
                                "Máy in Canon LBP 2900",
                                "purchaseDate",
                                "2026-01-06",
                                "amount",
                                2_300_000L,
                                "receiptAttachmentId",
                                receipt))))));
    assertThat(resubmitted.get("differenceAmount").asLong()).isEqualTo(-300_000L);
    String lineId = resubmitted.get("lines").get(0).get("id").asString();

    // AC9: confirm top-up
    HttpResponse<String> confirmed =
        hr.post(
            "/api/v1/advances/" + advId + "/settlement/confirm",
            write(Map.of("method", "BANK_TRANSFER", "note", "Đã chi bù 300k")));
    assertThat(confirmed.statusCode()).isEqualTo(200);
    assertThat(read(confirmed).get("status").asString()).isEqualTo("SETTLED");

    // AC12: create asset from line
    String assetTypeId =
        read(hr.post(
                "/api/v1/asset-types?companyId=" + companyId,
                write(Map.of("name", "Máy in", "codePrefix", "MI"))))
            .get("id")
            .asString();
    HttpResponse<String> assetCreated =
        hr.post(
            "/api/v1/advances/" + advId + "/settlement-lines/" + lineId + "/asset",
            write(
                Map.of(
                    "typeId",
                    assetTypeId,
                    "name",
                    "Máy in Canon LBP 2900",
                    "value",
                    2_300_000L,
                    "purchaseDate",
                    "2026-01-06")));
    assertThat(assetCreated.statusCode()).as(assetCreated.body()).isEqualTo(201);
    JsonNode linkedLine = read(assetCreated).get("lines").get(0);
    assertThat(linkedLine.get("assetCode").asString()).isEqualTo("MI-0001");
    String assetId = linkedLine.get("assetId").asString();
    assertThat(read(hr.get("/api/v1/assets/" + assetId)).get("sourceRef").asString())
        .isEqualTo("advance-line:" + lineId);

    // Duplicate asset creation from same line -> 409
    assertThat(
            hr.post(
                    "/api/v1/advances/" + advId + "/settlement-lines/" + lineId + "/asset",
                    write(Map.of("typeId", assetTypeId, "name", "Dup")))
                .statusCode())
        .isEqualTo(409);

    // AC14: colleague cannot view; other company gets 404
    Person colleague = createPerson(companyId, unitId, "Phạm Đồng Nghiệp", "Nhân viên", null);
    ApiClient colleagueClient = login(colleague.email());
    assertThat(colleagueClient.get("/api/v1/advances/" + advId).statusCode()).isEqualTo(403);

    String otherCompany = createCompany();
    ApiClient otherHr = login(createUserWithRole(otherCompany, "HR"));
    assertThat(otherHr.get("/api/v1/advances/" + advId).statusCode()).isEqualTo(404);
  }

  // ------------------------------------------------------------------------------- Edge: virus,
  // settings, systemOnly

  @Test
  void enforcesReceiptScanSettingsAndBlocksDirectSystemTemplateSubmit() {
    String advId = submitAndApprove(1_000_000L, "Mua vật tư");
    // Settings update
    JsonNode settings = read(hr.get("/api/v1/companies/" + companyId + "/advance-settings"));
    assertThat(settings.get("settlementDays").asInt()).isEqualTo(15);
    HttpResponse<String> updated =
        hr.put(
            "/api/v1/companies/" + companyId + "/advance-settings",
            write(Map.of("settlementDays", 30, "version", settings.get("version").asLong())));
    assertThat(updated.statusCode()).isEqualTo(200);
    assertThat(read(updated).get("settlementDays").asInt()).isEqualTo(30);

    // Disburse and test ClamAV failure
    assertThat(
            hr.post(
                    "/api/v1/advances/" + advId + "/disburse",
                    write(
                        Map.of(
                            "amount",
                            1_000_000L,
                            "disbursedDate",
                            LocalDate.of(2026, 2, 1).toString(),
                            "method",
                            "CASH")))
                .statusCode())
        .isEqualTo(200);
    doThrow(new BusinessException(DocumentErrorCode.DOC_VIRUS_SCAN_UNAVAILABLE, "clamd down"))
        .when(scanner)
        .scan(anyString(), any());
    assertThat(uploadReceiptResponse(staffClient, advId, "r.png", PNG_BYTES).statusCode())
        .isEqualTo(503);

    // Direct /requests submit of ADVANCE_PURCHASE blocked 422
    JsonNode types = read(hr.get("/api/v1/companies/" + companyId + "/request-types"));
    String advTypeId = null;
    for (JsonNode t : types) {
      if ("ADVANCE_PURCHASE".equals(t.get("templateCode").asString())) {
        advTypeId = t.get("id").asString();
      }
    }
    assertThat(
            staffClient
                .post(
                    "/api/v1/companies/" + companyId + "/requests",
                    write(Map.of("requestTypeId", advTypeId, "values", Map.of())))
                .statusCode())
        .isEqualTo(422);
  }

  // ------------------------------------------------------------------------------- helpers

  private String submitAndApprove(long amount, String purpose) {
    JsonNode created =
        read(
            staffClient.post(
                "/api/v1/companies/" + companyId + "/advances",
                write(
                    Map.of(
                        "requestedAmount", amount,
                        "category", "STATIONERY",
                        "purpose", purpose))));
    String id = created.get("id").asString();
    String reqId = created.get("workflowRequestId").asString();
    assertThat(managerClient.post("/api/v1/requests/" + reqId + "/approve", "{}").statusCode())
        .isEqualTo(200);
    await()
        .atMost(Duration.ofSeconds(5))
        .untilAsserted(() ->
            assertThat(read(staffClient.get("/api/v1/advances/" + id)).get("status").asString())
                .isEqualTo("PENDING_DISBURSEMENT"));
    return id;
  }

  private String uploadReceipt(ApiClient client, String advId, String name, byte[] bytes) {
    HttpResponse<String> res = uploadReceiptResponse(client, advId, name, bytes);
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("attachmentId").asString();
  }

  private HttpResponse<String> uploadReceiptResponse(
      ApiClient client, String advId, String name, byte[] bytes) {
    String contentType = name.endsWith(".pdf") ? "application/pdf" : "image/png";
    return client.postMultipart(
        "/api/v1/advances/" + advId + "/receipts", "file", name, contentType, bytes);
  }

  private String createCompany() {
    String code = "ADV" + SEQ.incrementAndGet();
    String prefix = "AD" + (SEQ.get() % 100000);
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies",
            write(Map.of("code", code, "name", "Công ty " + code, "employeeCodePrefix", prefix)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String createUnit(String companyId, String name) {
    String code = "U" + SEQ.incrementAndGet();
    HttpResponse<String> res =
        admin.post(
            "/api/v1/companies/" + companyId + "/units",
            write(Map.of("code", code, "name", name, "type", "BRANCH")));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return read(res).get("id").asString();
  }

  private String createUserWithRole(String companyId, String roleName) {
    String email = "adv-" + SEQ.incrementAndGet() + "@hrm.test";
    Account acc =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    String roleId = findRoleId(companyId, roleName);
    HttpResponse<String> res =
        admin.put(
            "/api/v1/accounts/" + acc.getId() + "/companies/" + companyId + "/role",
            write(Map.of("roleId", roleId)));
    assertThat(res.statusCode()).as(res.body()).isIn(200, 201, 204);
    return email;
  }

  private Person createPerson(
      String companyId, String unitId, String fullName, String roleName, String managerId) {
    String email = "adv-emp-" + SEQ.incrementAndGet() + "@hrm.test";
    Account acc =
        accounts.saveAndFlush(
            new Account(email, passwordEncoder.encode(PASSWORD), AccountStatus.ACTIVE));
    String roleId = findRoleId(companyId, roleName);
    Map<String, Object> assignBody = new LinkedHashMap<>();
    assignBody.put("roleId", roleId);
    if ("Quản lý".equals(roleName)) {
      assignBody.put("unitId", unitId);
    }
    HttpResponse<String> roleRes =
        admin.put(
            "/api/v1/accounts/" + acc.getId() + "/companies/" + companyId + "/role",
            write(assignBody));
    assertThat(roleRes.statusCode()).as(roleRes.body()).isIn(200, 204);
    String nationalId = String.format("%012d", SEQ.incrementAndGet());
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("companyId", companyId);
    body.put("unitId", unitId);
    body.put("fullName", fullName);
    body.put("dateOfBirth", "1992-05-10");
    body.put("gender", "MALE");
    body.put("nationalId", nationalId);
    body.put("phone", "0912345678");
    body.put("email", email);
    body.put("hireDate", "2024-01-01");
    body.put("jobTitle", "Chuyên viên");
    if (managerId != null) {
      body.put("managerId", managerId);
    }
    HttpResponse<String> emp = admin.post("/api/v1/employees", write(body));
    assertThat(emp.statusCode()).as(emp.body()).isEqualTo(201);
    return new Person(read(emp).get("id").asString(), email);
  }

  private String findRoleId(String companyId, String roleName) {
    JsonNode roles = read(admin.get("/api/v1/companies/" + companyId + "/roles"));
    for (JsonNode r : roles) {
      if (roleName.equals(r.get("name").asString())) {
        return r.get("id").asString();
      }
    }
    throw new AssertionError("Role not found: " + roleName);
  }

  private ApiClient login(String email) {
    ApiClient client = new ApiClient(port).login(email, PASSWORD);
    clients.add(client);
    return client;
  }

  private JsonNode read(HttpResponse<String> res) {
    return json.readTree(res.body());
  }

  private String write(Object value) {
    return json.writeValueAsString(value);
  }

  private record Person(String employeeId, String email) {}
}
