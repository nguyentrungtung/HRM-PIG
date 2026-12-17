package vn.hrmpig.payroll.internal.controller;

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
import vn.hrmpig.payroll.internal.service.SalaryOpeningImportService;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.ImportResult;

/** Opening employee salary Excel import (US-53, BR-44, AC4, AC6); see docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class SalaryOpeningImportController {

  private static final List<String> REQUIRED =
      List.of("Mã nhân viên", "Ngày hiệu lực", "Lương cơ bản", "Lương đóng bảo hiểm");

  private final SalaryOpeningImportService service;

  SalaryOpeningImportController(SalaryOpeningImportService service) {
    this.service = service;
  }

  @GetMapping("/salary-opening-import-template")
  ResponseEntity<byte[]> template() {
    return ExcelSheets.download(
        "mau-nhap-luong-dau-ky.xlsx", SalaryOpeningImportService.template());
  }

  @PostMapping(
      value = "/companies/{companyId}/employee-salaries/opening-imports",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ImportResult importSalaries(
      @PathVariable UUID companyId, @RequestPart("file") MultipartFile file) {
    service.checkImportAccess(companyId);
    return new ImportResult(service.importRows(companyId, ExcelImports.read(file, REQUIRED)));
  }
}
