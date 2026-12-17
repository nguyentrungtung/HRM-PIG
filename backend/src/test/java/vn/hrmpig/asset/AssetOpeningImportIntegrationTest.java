package vn.hrmpig.asset;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import vn.hrmpig.support.AbstractApiIntegrationTest;
import vn.hrmpig.support.ApiClient;
import vn.hrmpig.support.HrFixture;
import vn.hrmpig.support.TestWorkbooks;

/**
 * Integration tests for opening asset Excel import (TASK-075, US-53, BR-44, AC5, AC6): 50 assigned
 * assets, idempotent re-import without duplicate assets or redundant events, all-or-nothing
 * rollback on row errors, and ASSETS:CREATE + data-scope checks.
 */
class AssetOpeningImportIntegrationTest extends AbstractApiIntegrationTest {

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

  private String companyId;
  private String unitOneId;
  private String unitTwoId;
  private ApiClient hr;
  private ApiClient manager;
  private ApiClient unitAssetImporter;

  @BeforeEach
  void setUp() {
    companyId = fx.newCompany("A" + HrFixture.suffix().substring(0, 5));
    unitOneId = fx.newUnit(companyId, "U1" + HrFixture.suffix().substring(0, 4), "Phòng A");
    unitTwoId = fx.newUnit(companyId, "U2" + HrFixture.suffix().substring(0, 4), "Phòng B");
    hr = fx.userWithRole(companyId, "HR");
    manager = fx.userWithRole(companyId, "Quản lý");
    unitAssetImporter =
        fx.userWithCustomRole(
            companyId,
            "UNIT",
            unitOneId,
            false,
            List.of(
                Map.of("feature", "ASSETS", "action", "VIEW"),
                Map.of("feature", "ASSETS", "action", "CREATE")));

    HttpResponse<String> typeRes =
        hr.post(
            "/api/v1/asset-types?companyId=" + companyId,
            fx.write(Map.of("name", "Laptop", "codePrefix", "LT")));
    assertThat(typeRes.statusCode()).as(typeRes.body()).isEqualTo(201);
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
      empCodes.add(fx.employeeCode(id));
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
            queryCount(
                "select count(*) from ast_asset where company_id = ?::uuid and status = 'IN_USE'",
                companyId))
        .isEqualTo(50);
    assertThat(
            queryCount(
                "select count(*) from ast_asset_event where company_id = ?::uuid"
                    + " and action = 'ASSIGNED'",
                companyId))
        .isEqualTo(50);
    assertThat(
            queryCount(
                "select count(*) from audit_log where company_id = ?::uuid"
                    + " and entity_type = 'ASSET' and action = 'CREATE'",
                companyId))
        .isEqualTo(50);

    HttpResponse<String> again = upload(hr, companyId, file);
    assertThat(again.statusCode()).as(again.body()).isEqualTo(200);
    assertThat(fx.read(again).get("imported").asInt()).isEqualTo(50);
    assertThat(queryCount("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isEqualTo(50);
    assertThat(
            queryCount(
                "select count(*) from ast_asset_event where company_id = ?::uuid", companyId))
        .isEqualTo(50);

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
    assertThat(queryCount("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isEqualTo(51);
    assertThat(
            queryCount(
                "select count(*) from ast_asset where company_id = ?::uuid and status = 'IN_STOCK'",
                companyId))
        .isEqualTo(1);
    assertThat(
            queryCount(
                "select count(*) from ast_asset_event where company_id = ?::uuid", companyId))
        .isEqualTo(52);

    // Updating assigned date for unchanged holder updates `since` without duplicating AssetEvent.
    byte[] dateFixOnly =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of(
                    "LT-0001",
                    "Laptop Dell 1 (sửa ngày cấp)",
                    "LT",
                    empCodes.get(1),
                    "20/04/2026",
                    "22.000.000",
                    "SN-1",
                    "Dell VN",
                    "")));
    assertThat(upload(hr, companyId, dateFixOnly).statusCode()).isEqualTo(200);
    String updatedSince =
        owner.queryForObject(
            "select since::text from ast_asset where company_id = ?::uuid and code = 'LT-0001'",
            String.class,
            companyId);
    assertThat(updatedSince).isEqualTo("2026-04-20");
    assertThat(
            queryCount(
                "select count(*) from ast_asset_event where company_id = ?::uuid", companyId))
        .isEqualTo(52);
  }

  @Test
  void rollsBackAllRowsOnErrorsAndChecksAssetCreatePermissionAndScope() {
    String codeOne = fx.employeeCode(fx.newEmployee(companyId, unitOneId));
    final String codeTwo = fx.employeeCode(fx.newEmployee(companyId, unitTwoId));

    List<List<String>> rows = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      rows.add(
          List.of(
              "LT-100" + i, "Laptop " + i, "LT", codeOne, "01/03/2026", "15000000", "", "", ""));
    }
    rows.add(
        List.of("LT-1007", "Laptop 7", "LT", "KHONG-CO", "01/03/2026", "15000000", "", "", ""));
    rows.add(List.of("LT-1008", "Laptop 8", "LT", codeOne, "", "15000000", "", "", ""));
    rows.add(List.of("LT-1009", "Laptop 9", "NOPE", codeOne, "01/03/2026", "15000000", "", "", ""));

    HttpResponse<String> badRes = upload(hr, companyId, TestWorkbooks.of(HEADER, rows));
    assertThat(badRes.statusCode()).as(badRes.body()).isEqualTo(422);
    JsonNode problem = fx.read(badRes);
    assertThat(problem.get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(problem.get("totalRows").asInt()).isEqualTo(10);
    assertThat(problem.get("errors")).hasSize(3);
    assertThat(queryCount("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isZero();

    byte[] outOfScope =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of("LT-2001", "Laptop A", "LT", codeOne, "01/03/2026", "", "", "", ""),
                List.of("LT-2002", "Laptop B", "LT", codeTwo, "01/03/2026", "", "", "", "")));
    assertThat(upload(unitAssetImporter, companyId, outOfScope).statusCode()).isEqualTo(422);
    assertThat(queryCount("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isZero();

    byte[] validOne =
        TestWorkbooks.of(
            HEADER,
            List.of(List.of("LT-3001", "Laptop OK", "LT", codeOne, "01/03/2026", "", "", "", "")));
    assertThat(upload(manager, companyId, validOne).statusCode()).isEqualTo(403);
    // Auth runs BEFORE untrusted file decompression/parsing (403, never 422).
    assertThat(upload(manager, companyId, "not-an-xlsx".getBytes()).statusCode()).isEqualTo(403);
  }

  @Test
  void rejectsOutOfScopeExistingAssetAndDisposedOrBrokenAssetOnReimport() {
    String empOneId = fx.newEmployee(companyId, unitOneId);
    String empTwoId = fx.newEmployee(companyId, unitTwoId);
    String codeOne = fx.employeeCode(empOneId);
    String codeTwo = fx.employeeCode(empTwoId);

    byte[] initial =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of("LT-U2", "Laptop phòng B", "LT", codeTwo, "01/03/2026", "", "", "", ""),
                List.of("LT-DISP", "Laptop cũ", "LT", "", "", "10.000.000", "", "", "")));
    assertThat(upload(hr, companyId, initial).statusCode()).isEqualTo(200);

    // Unit-1 importer cannot hijack or release an asset currently held by a Unit-2 employee.
    byte[] hijackAttempt =
        TestWorkbooks.of(
            HEADER,
            List.of(
                List.of("LT-NEW1", "Laptop mới A", "LT", codeOne, "01/04/2026", "", "", "", ""),
                List.of("LT-U2", "Chiếm dụng", "LT", codeOne, "01/04/2026", "", "", "", "")));
    HttpResponse<String> hijackRes = upload(unitAssetImporter, companyId, hijackAttempt);
    assertThat(hijackRes.statusCode()).as(hijackRes.body()).isEqualTo(422);
    assertThat(fx.read(hijackRes).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    assertThat(queryCount("select count(*) from ast_asset where company_id = ?::uuid", companyId))
        .isEqualTo(2);
    String currentHolder =
        owner.queryForObject(
            "select holder_employee_id::text from ast_asset where company_id = ?::uuid"
                + " and code = 'LT-U2'",
            String.class,
            companyId);
    assertThat(currentHolder).isEqualTo(empTwoId);

    // Disposed / broken assets cannot be resurrected by opening import (BR-31).
    String disposedId =
        owner.queryForObject(
            "select id::text from ast_asset where company_id = ?::uuid and code = 'LT-DISP'",
            String.class,
            companyId);
    HttpResponse<String> disposeRes =
        hr.post(
            "/api/v1/assets/" + disposedId + "/status",
            fx.write(Map.of("change", "DISPOSE", "date", "2026-04-01", "note", "Thanh lý")));
    assertThat(disposeRes.statusCode()).as(disposeRes.body()).isEqualTo(200);

    byte[] resurrectAttempt =
        TestWorkbooks.of(
            HEADER,
            List.of(List.of("LT-DISP", "Hồi sinh", "LT", codeOne, "02/04/2026", "", "", "", "")));
    HttpResponse<String> resRes = upload(hr, companyId, resurrectAttempt);
    assertThat(resRes.statusCode()).as(resRes.body()).isEqualTo(422);
    assertThat(fx.read(resRes).get("code").asString()).isEqualTo("COMMON_IMPORT_ROWS_INVALID");
    String status =
        owner.queryForObject(
            "select status from ast_asset where id = ?::uuid", String.class, disposedId);
    assertThat(status).isEqualTo("DISPOSED");
  }

  private HttpResponse<String> upload(ApiClient client, String cid, byte[] bytes) {
    return client.postMultipart(
        "/api/v1/companies/" + cid + "/assets/opening-imports",
        "file",
        "tai-san.xlsx",
        TestWorkbooks.XLSX,
        bytes);
  }
}
