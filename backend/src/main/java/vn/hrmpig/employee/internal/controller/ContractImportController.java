package vn.hrmpig.employee.internal.controller;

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
import vn.hrmpig.employee.internal.service.contract.ContractImportService;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelSheets;
import vn.hrmpig.shared.excel.ImportResult;

/** Opening labour contracts from Excel (TASK-036 AC6); see docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class ContractImportController {

  private static final List<String> REQUIRED =
      List.of("Mã nhân viên", "Số hợp đồng", "Loại hợp đồng", "Ngày bắt đầu");

  private final ContractImportService service;

  ContractImportController(ContractImportService service) {
    this.service = service;
  }

  @GetMapping("/contract-import-template")
  ResponseEntity<byte[]> template() {
    return ExcelSheets.download("mau-nhap-hop-dong.xlsx", ContractImportService.template());
  }

  @PostMapping(
      value = "/companies/{companyId}/contract-imports",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ImportResult importContracts(
      @PathVariable UUID companyId, @RequestPart("file") MultipartFile file) {
    return new ImportResult(service.importRows(companyId, ExcelImports.read(file, REQUIRED)));
  }
}
