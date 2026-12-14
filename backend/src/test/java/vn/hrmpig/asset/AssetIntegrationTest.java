package vn.hrmpig.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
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

/** US-37, US-39 (TASK-060): asset catalogue, generated codes, holders, history and isolation. */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AssetIntegrationTest extends IntegrationTestSupport {

  private static final String PASSWORD = "asset-test-password-123"; // kit:allow-secret
  private static final AtomicLong SEQ = new AtomicLong(970_000_000_000L);
  private static final byte[] PNG_BYTES = {
    (byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'
  };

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
  private JdbcTemplate owner;

  @BeforeEach
  void setUp() {
    fakeBucket.clear();
    when(storage.defaultBucket()).thenReturn("employee-docs");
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
    String adminEmail = "asset-admin-" + UUID.randomUUID() + "@hrm.local";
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

  // TC-01 / AC1
  @Test
  void createsWithGeneratedCode() throws Exception {
    UUID companyId = createCompany("AS1");
    UUID typeId = createType(companyId, "Laptop", "LT");

    JsonNode first = createAsset(companyId, typeId, null, "Laptop Dell 5420", "SN123");
    assertThat(first.get("code").asText()).isEqualTo("LT-0001");
    assertThat(first.get("status").asText()).isEqualTo("IN_STOCK");
    assertThat(first.get("serial").asText()).isEqualTo("SN123");
    assertThat(first.get("typeName").asText()).isEqualTo("Laptop");

    JsonNode manual = createAsset(companyId, typeId, "LT-0002", "Laptop nhập tay", null);
    assertThat(manual.get("code").asText()).isEqualTo("LT-0002");
    JsonNode third = createAsset(companyId, typeId, null, "Laptop thứ ba", null);
    assertThat(third.get("code").asText()).isEqualTo("LT-0003");

    UUID id = UUID.fromString(first.get("id").asText());
    JsonNode events = json.readTree(admin.get("/api/v1/assets/" + id + "/events").body());
    assertThat(events.size()).isEqualTo(1);
    assertThat(events.get(0).get("action").asText()).isEqualTo("CREATED");
  }

  // TC-19: search text is literal (backslash, %, _ are not wildcards)
  @Test
  void searchesWithLiteralText() throws Exception {
    UUID companyId = createCompany("AS19");
    UUID typeId = createType(companyId, "Laptop", "LT");
    createAsset(companyId, typeId, null, "Ổ cứng 100% mới", "C:\\SN_1");
    createAsset(companyId, typeId, null, "Ổ cứng cũ", "SN21");

    for (String q : List.of("\\", "100%", "_1", "c:\\sn")) {
      HttpResponse<String> res =
          admin.get(
              "/api/v1/assets?companyId="
                  + companyId
                  + "&q="
                  + java.net.URLEncoder.encode(q, java.nio.charset.StandardCharsets.UTF_8));
      assertThat(res.statusCode()).as(q + " → " + res.body()).isEqualTo(200);
      assertThat(json.readTree(res.body()).get("totalElements").asLong()).as(q).isEqualTo(1);
    }
  }

  // TC-02 / AC2
  @Test
  void rejectsDuplicateCode() throws Exception {
    UUID companyId = createCompany("AS2");
    UUID typeId = createType(companyId, "Laptop", "LT");
    createAsset(companyId, typeId, "LT-0001", "Laptop A", null);

    HttpResponse<String> dup =
        admin.post(
            "/api/v1/assets?companyId=" + companyId,
            json.writeValueAsString(assetBody(typeId, "lt-0001", "Laptop B", null)));
    assertThat(dup.statusCode()).isEqualTo(409);
    assertThat(dup.body()).contains("ASSET_CODE_TAKEN");

    JsonNode other = createAsset(companyId, typeId, "LT-0009", "Laptop C", null);
    Map<String, Object> edit = assetBody(typeId, "LT-0001", "Laptop C", null);
    edit.put("version", other.get("version").asLong());
    HttpResponse<String> renamed =
        admin.put("/api/v1/assets/" + other.get("id").asText(), json.writeValueAsString(edit));
    assertThat(renamed.statusCode()).isEqualTo(409);
    assertThat(renamed.body()).contains("ASSET_CODE_TAKEN");
  }

  // TC-03 / AC3
  @Test
  void rejectsDisposeWhileHeld() throws Exception {
    UUID companyId = createCompany("AS3");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID employeeId = createEmployee(companyId, unitId, "Nguyễn Văn X");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));
    assertThat(assign(assetId, Map.of("employeeId", employeeId)).statusCode()).isEqualTo(200);

    HttpResponse<String> dispose = changeStatus(assetId, "DISPOSE");
    assertThat(dispose.statusCode()).isEqualTo(409);
    assertThat(dispose.body()).contains("ASSET_HELD");

    assertThat(returnAsset(assetId, "GOOD").statusCode()).isEqualTo(200);
    HttpResponse<String> disposed = changeStatus(assetId, "DISPOSE");
    assertThat(disposed.statusCode()).isEqualTo(200);
    assertThat(json.readTree(disposed.body()).get("status").asText()).isEqualTo("DISPOSED");
  }

  // TC-05 / AC5
  @Test
  void showsAssetToViewer() throws Exception {
    UUID companyId = createCompany("AS5");
    UUID unitId = createUnit(companyId, "Hành chính");
    UUID typeId = createType(companyId, "Máy in", "MI");
    UUID assetId = id(createAsset(companyId, typeId, null, "Máy in Canon", null));

    ApiClient hr = createUserWithRole(companyId, unitId, "COMPANY", List.of("ASSETS:VIEW"));
    HttpResponse<String> res = hr.get("/api/v1/assets/" + assetId);
    assertThat(res.statusCode()).isEqualTo(200);
    assertThat(json.readTree(res.body()).get("code").asText()).isEqualTo("MI-0001");
  }

  // TC-06 / AC6
  @Test
  void hidesAssetWithoutPermission() throws Exception {
    UUID companyId = createCompany("AS6");
    UUID unitId = createUnit(companyId, "Hành chính");
    UUID typeId = createType(companyId, "Máy in", "MI");
    UUID assetId = id(createAsset(companyId, typeId, null, "Máy in Canon", null));

    ApiClient staff = createUserWithRole(companyId, unitId, "COMPANY", List.of("EMPLOYEES:VIEW"));
    HttpResponse<String> forbidden = staff.get("/api/v1/assets/" + assetId);
    assertThat(forbidden.statusCode()).isEqualTo(403);
    assertThat(forbidden.body()).doesNotContain("Máy in Canon");

    UUID otherCompany = createCompany("AS6B");
    UUID otherUnit = createUnit(otherCompany, "Hành chính");
    ApiClient otherHr =
        createUserWithRole(otherCompany, otherUnit, "COMPANY", List.of("ASSETS:VIEW"));
    HttpResponse<String> hidden = otherHr.get("/api/v1/assets/" + assetId);
    assertThat(hidden.statusCode()).isEqualTo(404);
    assertThat(hidden.body()).doesNotContain("Máy in Canon");
  }

  // TC-07 / AC7
  @Test
  void assignsToEmployeeAndLogsEvent() throws Exception {
    UUID companyId = createCompany("AS7");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID employeeId = createEmployee(companyId, unitId, "Nguyễn Văn X");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));

    HttpResponse<String> res =
        assign(assetId, Map.of("employeeId", employeeId, "note", "Cấp cho nhân viên mới"));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode asset = json.readTree(res.body());
    assertThat(asset.get("status").asText()).isEqualTo("IN_USE");
    assertThat(asset.get("holderEmployeeId").asText()).isEqualTo(employeeId.toString());
    assertThat(asset.get("holderName").asText()).isEqualTo("Nguyễn Văn X");
    assertThat(asset.get("since").asText()).isEqualTo("2027-01-05");

    JsonNode events = json.readTree(admin.get("/api/v1/assets/" + assetId + "/events").body());
    JsonNode latest = events.get(0);
    assertThat(latest.get("action").asText()).isEqualTo("ASSIGNED");
    assertThat(latest.get("eventDate").asText()).isEqualTo("2027-01-05");
    assertThat(latest.get("holderName").asText()).isEqualTo("Nguyễn Văn X");
    assertThat(latest.get("actorEmail").asText()).startsWith("asset-admin-");
  }

  // TC-08 / AC8
  @Test
  void rejectsAssignWhileHeld() throws Exception {
    UUID companyId = createCompany("AS8");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID x = createEmployee(companyId, unitId, "Nguyễn Văn X");
    UUID y = createEmployee(companyId, unitId, "Trần Văn Y");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));
    assertThat(assign(assetId, Map.of("employeeId", x)).statusCode()).isEqualTo(200);

    HttpResponse<String> again = assign(assetId, Map.of("employeeId", y));
    assertThat(again.statusCode()).isEqualTo(409);
    assertThat(again.body()).contains("ASSET_NOT_IN_STOCK");
  }

  // TC-09 / AC9
  @Test
  void returnsAsBroken() throws Exception {
    UUID companyId = createCompany("AS9");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID x = createEmployee(companyId, unitId, "Nguyễn Văn X");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));
    assign(assetId, Map.of("employeeId", x));

    HttpResponse<String> res = returnAsset(assetId, "BROKEN");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode asset = json.readTree(res.body());
    assertThat(asset.get("status").asText()).isEqualTo("BROKEN");
    assertThat(asset.get("holderEmployeeId").isNull()).isTrue();

    JsonNode latest =
        json.readTree(admin.get("/api/v1/assets/" + assetId + "/events").body()).get(0);
    assertThat(latest.get("action").asText()).isEqualTo("RETURNED");
    assertThat(latest.get("condition").asText()).isEqualTo("BROKEN");
  }

  // TC-10 / AC10
  @Test
  void placesAtLocation() throws Exception {
    UUID companyId = createCompany("AS10");
    UUID office = createUnit(companyId, "Văn phòng");
    UUID typeId = createType(companyId, "Máy chiếu", "MC");
    UUID assetId = id(createAsset(companyId, typeId, null, "Máy chiếu Epson", null));

    HttpResponse<String> res =
        assign(assetId, Map.of("unitId", office, "locationNote", "Phòng họp tầng 3"));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode asset = json.readTree(res.body());
    assertThat(asset.get("status").asText()).isEqualTo("IN_USE");
    assertThat(asset.get("locationUnitId").asText()).isEqualTo(office.toString());
    assertThat(asset.get("locationNote").asText()).isEqualTo("Phòng họp tầng 3");
    assertThat(asset.get("holderEmployeeId").isNull()).isTrue();

    HttpResponse<String> both =
        assign(
            id(createAsset(companyId, typeId, null, "Máy chiếu 2", null)),
            Map.of("unitId", office, "employeeId", UUID.randomUUID()));
    assertThat(both.statusCode()).isEqualTo(400);

    UUID otherCompany = createCompany("AS10B");
    UUID foreignUnit = createUnit(otherCompany, "Kho");
    HttpResponse<String> foreign =
        assign(
            id(createAsset(companyId, typeId, null, "Máy chiếu 3", null)),
            Map.of("unitId", foreignUnit));
    assertThat(foreign.statusCode()).isEqualTo(400);
  }

  // TC-11 / AC11
  @Test
  void listsOnlyMyAssets() throws Exception {
    UUID companyId = createCompany("AS11");
    UUID unitId = createUnit(companyId, "Phòng Kỹ thuật");
    UUID x = createEmployee(companyId, unitId, "Nguyễn Văn X");
    UUID y = createEmployee(companyId, unitId, "Trần Văn Y");
    UUID typeId = createType(companyId, "Laptop", "LT");
    assign(id(createAsset(companyId, typeId, null, "Laptop X1", null)), Map.of("employeeId", x));
    assign(id(createAsset(companyId, typeId, null, "Laptop X2", null)), Map.of("employeeId", x));
    assign(id(createAsset(companyId, typeId, null, "Laptop Y1", null)), Map.of("employeeId", y));

    ApiClient staffX = createUserWithRole(companyId, unitId, "SELF", List.of("EMPLOYEES:VIEW"));
    UUID staffAccount = accountIdOf(staffX);
    owner.update("update emp_employee set account_id = ? where id = ?", staffAccount, x);

    HttpResponse<String> res = staffX.get("/api/v1/assets/mine");
    assertThat(res.statusCode()).as(res.body()).isEqualTo(200);
    JsonNode mine = json.readTree(res.body());
    assertThat(mine.size()).isEqualTo(2);
    assertThat(Set.of(mine.get(0).get("name").asText(), mine.get(1).get("name").asText()))
        .containsExactlyInAnyOrder("Laptop X1", "Laptop X2");
    assertThat(staffX.get("/api/v1/assets?companyId=" + companyId).statusCode()).isEqualTo(403);
  }

  // TC-12 / AC12
  @Test
  void isolatesCompanies() throws Exception {
    UUID companyA = createCompany("AS12A");
    UUID unitA = createUnit(companyA, "Hành chính");
    UUID companyB = createCompany("AS12B");
    createAsset(companyA, createType(companyA, "Laptop", "LT"), null, "Laptop A", null);
    createAsset(companyB, createType(companyB, "Laptop", "LT"), null, "Laptop B", null);

    ApiClient hrA = createUserWithRole(companyA, unitA, "COMPANY", List.of("ASSETS:VIEW"));
    JsonNode pageA = json.readTree(hrA.get("/api/v1/assets?companyId=" + companyA).body());
    assertThat(pageA.get("totalElements").asLong()).isEqualTo(1);
    assertThat(pageA.get("content").get(0).get("name").asText()).isEqualTo("Laptop A");
    assertThat(hrA.get("/api/v1/assets?companyId=" + companyB).statusCode()).isEqualTo(403);
  }

  // TC-13
  @Test
  void validatesFields() throws Exception {
    UUID companyId = createCompany("AS13");
    UUID typeId = createType(companyId, "Laptop", "LT");

    Map<String, Object> blank = assetBody(typeId, null, " ", null);
    assertThat(
            admin
                .post("/api/v1/assets?companyId=" + companyId, json.writeValueAsString(blank))
                .statusCode())
        .isEqualTo(400);
    Map<String, Object> negative = assetBody(typeId, null, "Laptop", null);
    negative.put("value", -1);
    assertThat(
            admin
                .post("/api/v1/assets?companyId=" + companyId, json.writeValueAsString(negative))
                .statusCode())
        .isEqualTo(400);
    Map<String, Object> badPrefix = Map.of("name", "Bàn", "codePrefix", "b");
    assertThat(
            admin
                .post(
                    "/api/v1/asset-types?companyId=" + companyId,
                    json.writeValueAsString(badPrefix))
                .statusCode())
        .isEqualTo(400);
    HttpResponse<String> dupPrefix =
        admin.post(
            "/api/v1/asset-types?companyId=" + companyId,
            json.writeValueAsString(Map.of("name", "Laptop khác", "codePrefix", "LT")));
    assertThat(dupPrefix.statusCode()).isEqualTo(409);
    assertThat(dupPrefix.body()).contains("ASSET_TYPE_PREFIX_TAKEN");
  }

  // TC-14
  @Test
  void generatesUniqueCodesConcurrently() throws Exception {
    UUID companyId = createCompany("AS14");
    UUID typeId = createType(companyId, "Laptop", "LT");
    String body = json.writeValueAsString(assetBody(typeId, null, "Laptop", null));

    List<CompletableFuture<HttpResponse<String>>> calls = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      calls.add(
          CompletableFuture.supplyAsync(
              () -> admin.post("/api/v1/assets?companyId=" + companyId, body)));
    }
    Set<String> codes = new java.util.HashSet<>();
    for (CompletableFuture<HttpResponse<String>> call : calls) {
      HttpResponse<String> res = call.get();
      assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
      codes.add(json.readTree(res.body()).get("code").asText());
    }
    assertThat(codes).containsExactlyInAnyOrder("LT-0001", "LT-0002", "LT-0003", "LT-0004");
  }

  // TC-15
  @Test
  void eventsAreAppendOnly() throws Exception {
    UUID companyId = createCompany("AS15");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));

    assertThatThrownBy(() ->
            owner.update("update ast_asset_event set note = 'sửa' where asset_id = ?", assetId))
        .hasMessageContaining("append-only");
    assertThatThrownBy(
            () -> owner.update("delete from ast_asset_event where asset_id = ?", assetId))
        .hasMessageContaining("append-only");
  }

  // TC-16
  @Test
  void storesPhotoThroughAttachments() throws Exception {
    UUID companyId = createCompany("AS16");
    UUID typeId = createType(companyId, "Laptop", "LT");
    UUID assetId = id(createAsset(companyId, typeId, null, "Laptop", null));

    HttpResponse<String> ok =
        admin.postMultipart(
            "/api/v1/assets/" + assetId + "/photo", "file", "laptop.png", "image/png", PNG_BYTES);
    assertThat(ok.statusCode()).as(ok.body()).isEqualTo(200);
    assertThat(json.readTree(ok.body()).get("hasPhoto").asBoolean()).isTrue();
    assertThat(admin.get("/api/v1/assets/" + assetId + "/photo").statusCode()).isEqualTo(200);

    byte[] exe = "MZ fake executable".getBytes(StandardCharsets.US_ASCII);
    HttpResponse<String> wrongType =
        admin.postMultipart(
            "/api/v1/assets/" + assetId + "/photo", "file", "virus.png", "image/png", exe);
    assertThat(wrongType.statusCode()).isEqualTo(400);

    byte[] pdf = "%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII);
    HttpResponse<String> pdfPhoto =
        admin.postMultipart(
            "/api/v1/assets/" + assetId + "/photo", "file", "a.pdf", "application/pdf", pdf);
    assertThat(pdfPhoto.statusCode()).isEqualTo(400);

    doThrow(new BusinessException(DocumentErrorCode.DOC_VIRUS_DETECTED, "virus"))
        .when(scanner)
        .scan(eq("eicar.png"), any());
    HttpResponse<String> infected =
        admin.postMultipart(
            "/api/v1/assets/" + assetId + "/photo", "file", "eicar.png", "image/png", PNG_BYTES);
    assertThat(infected.statusCode()).isEqualTo(422);
  }

  private HttpResponse<String> assign(UUID assetId, Map<String, Object> fields) throws Exception {
    Map<String, Object> body = new LinkedHashMap<>(fields);
    body.put("date", "2027-01-05");
    return admin.post("/api/v1/assets/" + assetId + "/assignment", json.writeValueAsString(body));
  }

  private HttpResponse<String> returnAsset(UUID assetId, String condition) throws Exception {
    return admin.post(
        "/api/v1/assets/" + assetId + "/return",
        json.writeValueAsString(Map.of("condition", condition, "date", "2027-02-01")));
  }

  private HttpResponse<String> changeStatus(UUID assetId, String change) throws Exception {
    return admin.post(
        "/api/v1/assets/" + assetId + "/status",
        json.writeValueAsString(Map.of("change", change, "date", "2027-03-01")));
  }

  private UUID createType(UUID companyId, String name, String prefix) throws Exception {
    HttpResponse<String> res =
        admin.post(
            "/api/v1/asset-types?companyId=" + companyId,
            json.writeValueAsString(Map.of("name", name, "codePrefix", prefix)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return UUID.fromString(json.readTree(res.body()).get("id").asText());
  }

  private JsonNode createAsset(UUID companyId, UUID typeId, String code, String name, String serial)
      throws Exception {
    HttpResponse<String> res =
        admin.post(
            "/api/v1/assets?companyId=" + companyId,
            json.writeValueAsString(assetBody(typeId, code, name, serial)));
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
    return json.readTree(res.body());
  }

  private static Map<String, Object> assetBody(
      UUID typeId, String code, String name, String serial) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("typeId", typeId);
    body.put("code", code);
    body.put("name", name);
    body.put("serial", serial);
    return body;
  }

  private static UUID id(JsonNode node) {
    return UUID.fromString(node.get("id").asText());
  }

  private UUID accountIdOf(ApiClient c) throws Exception {
    return UUID.fromString(json.readTree(c.get("/api/v1/auth/me").body()).get("id").asText());
  }

  private ApiClient createUserWithRole(
      UUID companyId, UUID unitId, String scope, List<String> permissions) throws Exception {
    UUID roleId = UUID.randomUUID();
    UUID groupId = organization.groupId();
    owner.update(
        "insert into iam_role (id, group_id, company_id, name, scope, view_sensitive, created_at,"
            + " updated_at, version) values (?, ?, ?, ?, ?, false, ?, ?, 0)",
        roleId,
        groupId,
        companyId,
        "Role-" + roleId,
        scope,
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
    String email = "asset-user-" + UUID.randomUUID() + "@hrm.local";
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
    assertThat(res.statusCode()).as(res.body()).isEqualTo(201);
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
    body.put("email", "asset-emp-" + seq + "@hrm.local");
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
