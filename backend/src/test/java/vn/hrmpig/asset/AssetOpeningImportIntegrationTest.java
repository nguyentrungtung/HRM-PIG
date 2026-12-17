package vn.hrmpig.asset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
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
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.IntegrationTestSupport;
import vn.hrmpig.support.TestWorkbooks;

/**
 * Integration tests for opening asset Excel import (TASK-075, US-53, BR-44, AC5, AC6): 50 assigned
 * assets, idempotent re-import without duplicate assets or redundant events, all-or-nothing
 * rollback on row errors, and ASSETS:CREATE + data-scope checks.
 */
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
      "app.crypto.argon2.memory-kib=1024",
      "app.crypto.argon2.iterations=1",
      "server.servlet.session.cookie.secure=false",
      "management.health.mail.enabled=false"
    })
class AssetOpeningImportIntegrationTest extends IntegrationTestSupport {

  private static final List<String> HEADER =
      List.of(
          "Mã tài sản",
          "Tên tài sản",
          "Mã loại tài sản",
          "Mã nhân viên",
          "Ngày cấp",
          "Giá trị",
          "Serial",
          "Nhà cung cấp",
          "Ghi chú");

  @LocalServerPort private int port;
  @Autowired private AccountRepository accounts;
  @Autowired private PasswordEncoder passwordEncoder;
  @Autowired private JsonMapper json;
  @Autowired private OrganizationFacade organization;

  @MockitoBean private JavaMailSender mail;
  @MockitoBean private VirusScannerPort scanner;
  @MockitoBean private FileStoragePort storage;

  private HrFixture fx;
  private JdbcTemplate owner;
  private String companyId;
  private String unitOneId;
  private String unitTwoId;
  private ApiClient hr;
  private ApiClient manager;
  private ApiClient unitAssetImporter;

  @BeforeEach
  void setUp() {
    when(storage.defaultBucket()).thenReturn("test-bucket");
    doNothing().when(mail).send(any(SimpleMailMessage.class));
    owner = HrFixture.owner();
    fx = new HrFixture(port, accounts, passwordEncoder, json, organization);

    companyId = fx.newCompany("A" + HrFixture.suffix().substring(0, 5));
    unitOneId = fx.newUnit(companyId, "U1" + HrFixture.suffix().substring(0, 4), "Phòng A");
    unitTwoId = fx.newUnit(companyId, "U2" + HrFixture.suffix().substring(0, 4), "Phòng B");
    hr = fx.userWithRole(companyId, "HR");
    manager = fx.userWithRole(companyId, "Quản lý");
    unitAssetImporter = userWithAssetCreateUnitScope(unitOneId);

    HttpResponse<String> typeRes =
        hr.post(
            "/api/v1/asset-types?companyId=" + companyId,
            fx.write(Map.of("name", "Laptop", "codePrefix", "LT")));
    assertThat(typeRes.statusCode()).as(typeRes.body()).isEqualTo(201);
  }

  @AfterEach
  void tearDown() {
    if (fx != null) {
      fx.close();
    }
  }

  @Test
  void imports50AssignedAssetsIdempotentlyWithoutDuplicateEvents() throws Exception {
    HttpResponse<byte[]> tpl = hr.getBytes("/api/v1/asset-opening-import-template");
    assertThat(tpl.statusCode()).isEqualTo(200);
    try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(tpl.body()))) {
      assertThat(wb.getNumberOfSheets()).isEqualTo(2);
      assertThat(wb.getSheetAt(0).getRow(0).getCell(0).getStringCellValue())
          .isEqualTo("Mã tài sản");
    }

    List<String> empCodes = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      String id = fx.newEmployee(companyId, i % 2 == 0 ? unitOneId : unitTwoId);
      empCodes.add(fx.read(fx.admin().get("/api/v1/employees/" + id)).get("code").asString());
    }

    List<List<String>> rows = new ArrayList<>();
    for (int i = 0; i < 50; i++) {
      rows.add(
          List.of(
              String.format("LT-%04d", i + 1),
              "Laptop Dell " + (i + 1),
              "LT",
              empCodes.get(i),
              "01/03/2026",
              "22000000",
              "SN-" + (i + 1),
              "Dell VN",
              "Bàn giao đầu kỳ"));
    }
    byte[] file = TestWorkbooks.of(HEADER, rows);

    HttpResponse<String> first = upload(hr, companyId, file);
    assertThat(first.statusCode()).as(first.body()).isEqualTo(200);
    assertThat(fx.read(first).get("imported").asInt()).isEqualTo(50);
    assertThat(
            count(
                "select count(*) from ast_asset where company_id = ?::uuid and status = 'IN_USE'",
                companyId))
        .isEqualTo(50);
    assertThat(
            count(
                "select count(*) from ast_asset_event where company_id = ?::uuid"
                    + " and action = 'ASSIGNED'",
                companyId))
        .isEqualTo(50);
    assertThat(
            count(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'ASSET' and action = 'CREATE'",
                companyId))
        .isEqualTo(50);

    // Re-importing the exact same file creates zero duplicates and zero redundant AssetEvents
    HttpResponse<String> again = upload(hr, companyId, file);
    assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
    assertThat(fx.read(again).get("imported").asInt()).isEqualTo(50);
    assertThat(count("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isEqualTo(50);
    assertThat(count("select count(*) from ast_asset_event where company_id = ?::uuid", companyId))
        .isEqualTo(50);

    // Importing an unplaced asset creates IN_STOCK + CREATED event, and transferring LT-0001
    // to another holder appends exactly 1 new ASSIGNED event
    byte[] transferAndStock =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(
                    "LT-0001",
                    "Laptop Dell 1 (đổi người giữ)",
                    "Laptop",
                    empCodes.get(1),
                    "15/04/2026",
                    "22000000",
                    "SN-1",
                    "Dell VN",
                    ""),
                List.of(
                    "LT-9001",
                    "Laptop dự phòng kho",
                    "LT",
                    "",
                    "",
                    "20000000",
                    "SN-9001",
                    "Dell VN",
                    "Trong kho")));
    HttpResponse<String> third = upload(hr, companyId, transferAndStock);
    assertThat(third.statusCode()).as(third.body()).isEqualTo(200);
    assertThat(count("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isEqualTo(51);
    assertThat(
            count(
                "select count(*) from ast_asset where company_id = ?::uuid and status = 'IN_STOCK'",
                companyId))
        .isEqualTo(1);
    assertThat(count("select count(*) from ast_asset_event where company_id = ?::uuid", companyId))
        .isEqualTo(52);
  }

  @Test
  void rollsBackAllRowsOnErrorsAndChecksAssetCreatePermissionAndScope() {
    String empOneId = fx.newEmployee(companyId, unitOneId);
    String empTwoId = fx.newEmployee(companyId, unitTwoId);
    String codeOne =
        fx.read(fx.admin().get("/api/v1/employees/" + empOneId)).get("code").asString();
    final String codeTwo =
        fx.read(fx.admin().get("/api/v1/employees/" + empTwoId)).get("code").asString();

    List<List<String>> rows = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      rows.add(
          List.of(
              "LT-100" + i, "Laptop " + i, "LT", codeOne, "01/03/2026", "15000000", "", "", ""));
    }
    // Row 9 (index 7): unknown employee code
    rows.add(
        List.of("LT-1007", "Laptop 7", "LT", "KHONG-CO", "01/03/2026", "15000000", "", "", ""));
    // Row 10 (index 8): holder given but missing assigned date
    rows.add(List.of("LT-1008", "Laptop 8", "LT", codeOne, "", "15000000", "", "", ""));
    // Row 11 (index 9): unknown asset type
    rows.add(List.of("LT-1009", "Laptop 9", "NOPE", codeOne, "01/03/2026", "15000000", "", "", ""));

    HttpResponse<String> badRes = upload(hr, companyId, TestWorkbooks.of(HEADER, rows));
    assertThat(badRes.statusCode()).as(badRes.body()).isEqualTo(422);
    JsonNode problem = fx.read(badRes);
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("totalRows").asInt()).isEqualTo(10);
    assertThat(problem.get("errors")).hasSize(3);
    assertThat(count("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isZero();

    // Unit-scoped importer cannot assign asset to employee outside their unit
    byte[] outOfScope =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of("LT-2001", "Laptop A", "LT", codeOne, "01/03/2026", "", "", "", ""),
                List.of("LT-2002", "Laptop B", "LT", codeTwo, "01/03/2026", "", "", "", "")));
    assertThat(upload(unitAssetImporter, companyId, outOfScope).statusCode()).isEqualTo(422);
    assertThat(count("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isZero();

    // Manager lacks ASSETS:CREATE -> 403
    byte[] validOne =
        TestWorkbooks.of(
            HEADER,
            List.of(List.of("LT-3001", "Laptop OK", "LT", codeOne, "01/03/2026", "", "", "", "")));
    assertThat(upload(manager, companyId, validOne).statusCode()).isEqualTo(403);
  }

  private HttpResponse<String> upload(ApiClient client, String cid, byte[] bytes) {
    return client.postMultipart(
        "/api/v1/companies/" + cid + "/assets/opening-imports",
        "file",
        "tai-san.xlsx",
        TestWorkbooks.XLSX,
        bytes);
  }

  private ApiClient userWithAssetCreateUnitScope(String unitId) {
    HttpResponse<String> roleRes =
        fx.admin()
            .post(
                "/api/v1/companies/" + companyId + "/roles",
                fx.write(
                    Map.of(
                        "name",
                        "AssetUnit " + HrFixture.suffix(),
                        "scope",
                        "UNIT",
                        "viewSensitive",
                        false,
                        "permissions",
                        List.of(
                            Map.of("feature", "ASSETS", "action", "VIEW"),
                            Map.of("feature", "ASSETS", "action", "CREATE")))));
    assertThat(roleRes.statusCode()).as(roleRes.body()).isEqualTo(201);
    String roleId = fx.read(roleRes).get("id").asString();
    String email = fx.accountWithEmail("ast-imp-" + HrFixture.suffix().toLowerCase() + "@test.vn");
    String accId =
        owner.queryForObject(
            "select id::text from iam_account where email = ?", String.class, email);
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("roleId", roleId);
    body.put("unitId", unitId);
    HttpResponse<String> assign =
        fx.admin()
            .put("/api/v1/accounts/" + accId + "/companies/" + companyId + "/role", fx.write(body));
    assertThat(assign.statusCode()).as(assign.body()).isIn(200, 201, 204);
    return fx.login(email);
  }

  private long count(String sql, Object... args) {
    Long value = owner.queryForObject(sql, Long.class, args);
    return value == null ? 0 : value;
  }
}
