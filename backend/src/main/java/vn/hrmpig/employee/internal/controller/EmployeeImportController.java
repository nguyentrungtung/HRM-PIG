package vn.hrmpig.employee.internal.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.employee.internal.service.importing.EmployeeImportJobResponse;
import vn.hrmpig.employee.internal.service.importing.EmployeeImportService;
import vn.hrmpig.employee.internal.service.importing.ImportWorkbooks;

/** Importing employee records from the Excel template (US-06); see docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1/employees")
class EmployeeImportController {

  private static final MediaType XLSX =
      MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  private final EmployeeImportService service;

  EmployeeImportController(EmployeeImportService service) {
    this.service = service;
  }

  @GetMapping("/import-template")
  ResponseEntity<byte[]> template() {
    return xlsx("mau-nhap-ho-so.xlsx", ImportWorkbooks.template());
  }

  @PostMapping(value = "/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ResponseEntity<EmployeeImportJobResponse> start(
      @RequestParam UUID companyId, @RequestPart("file") MultipartFile file) {
    EmployeeImportJobResponse job = service.start(companyId, file);
    return ResponseEntity.accepted()
        .location(URI.create("/api/v1/employees/imports/" + job.id()))
        .body(job);
  }

  @GetMapping("/imports/{id}")
  EmployeeImportJobResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @GetMapping("/imports/{id}/errors")
  ResponseEntity<byte[]> errors(@PathVariable UUID id) {
    return xlsx("bao-cao-loi-nhap-ho-so.xlsx", service.errorReport(id));
  }

  private static ResponseEntity<byte[]> xlsx(String name, byte[] body) {
    return ResponseEntity.ok()
        .contentType(XLSX)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(name, StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(body);
  }
}
