package vn.hrmpig.asset.internal.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.asset.internal.service.AssetOpeningImportService;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.ImportResult;

/** Opening assets from Excel (US-53, BR-44, AC5, AC6); see docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class AssetOpeningImportController {

  private static final List<String> REQUIRED =
      List.of("Mã tài sản", "Tên tài sản", "Mã loại tài sản");

  private final AssetOpeningImportService service;

  AssetOpeningImportController(AssetOpeningImportService service) {
    this.service = service;
  }

  @GetMapping("/asset-opening-import-template")
  ResponseEntity<byte[]> template() {
    return ExcelSheets.download(
        "mau-nhap-tai-san-dau-ky.xlsx", AssetOpeningImportService.template());
  }

  @PostMapping(
      value = "/companies/{companyId}/assets/opening-imports",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ImportResult importAssets(@PathVariable UUID companyId, @RequestPart("file") MultipartFile file) {
    service.checkImportAccess(companyId);
    return new ImportResult(service.importRows(companyId, ExcelImports.read(file, REQUIRED)));
  }
}
