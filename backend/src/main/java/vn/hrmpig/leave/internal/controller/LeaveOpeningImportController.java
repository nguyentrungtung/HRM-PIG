package vn.hrmpig.leave.internal.controller;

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
import vn.hrmpig.leave.internal.service.LeaveOpeningImportService;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.ImportResult;

/** Opening leave balances from Excel (TASK-036 AC5); see docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class LeaveOpeningImportController {

  private static final List<String> REQUIRED = List.of("Mã nhân viên", "Năm", "Số dư đầu kỳ");

  private final LeaveOpeningImportService service;

  LeaveOpeningImportController(LeaveOpeningImportService service) {
    this.service = service;
  }

  @GetMapping("/leave-opening-import-template")
  ResponseEntity<byte[]> template() {
    return ExcelSheets.download(
        "mau-nhap-quy-phep-dau-ky.xlsx", LeaveOpeningImportService.template());
  }

  @PostMapping(
      value = "/companies/{companyId}/leave-balances/opening-imports",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ImportResult importBalances(
      @PathVariable UUID companyId, @RequestPart("file") MultipartFile file) {
    return new ImportResult(service.importRows(companyId, ExcelImports.read(file, REQUIRED)));
  }
}
