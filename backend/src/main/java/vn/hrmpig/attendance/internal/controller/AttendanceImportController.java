package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.attendance.internal.dto.AttendanceCodeLinkRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceImportResultResponse;
import vn.hrmpig.attendance.internal.dto.ImportBatchSummaryResponse;
import vn.hrmpig.attendance.internal.dto.ImportFormat;
import vn.hrmpig.attendance.internal.dto.ImportMappingRequest;
import vn.hrmpig.attendance.internal.dto.ImportMappingResponse;
import vn.hrmpig.attendance.internal.dto.MachineTotalResponse;
import vn.hrmpig.attendance.internal.service.punch.AttendanceImportMappingService;
import vn.hrmpig.attendance.internal.service.punch.AttendanceImportService;

/** REST API for timekeeper column-mapping templates and punch file imports (US-21). */
@RestController
@RequestMapping("/api/v1")
class AttendanceImportController {

  private final AttendanceImportMappingService mappingService;
  private final AttendanceImportService importService;

  AttendanceImportController(
      AttendanceImportMappingService mappingService, AttendanceImportService importService) {
    this.mappingService = mappingService;
    this.importService = importService;
  }

  @GetMapping("/companies/{companyId}/attendance-import-mappings")
  List<ImportMappingResponse> listMappings(@PathVariable UUID companyId) {
    return mappingService.list(companyId);
  }

  @PostMapping("/companies/{companyId}/attendance-import-mappings")
  @ResponseStatus(HttpStatus.CREATED)
  ImportMappingResponse createMapping(
      @PathVariable UUID companyId, @Valid @RequestBody ImportMappingRequest body) {
    return mappingService.create(companyId, body);
  }

  @PutMapping("/attendance-import-mappings/{id}")
  ImportMappingResponse updateMapping(
      @PathVariable UUID id, @Valid @RequestBody ImportMappingRequest body) {
    return mappingService.update(id, body);
  }

  @DeleteMapping("/attendance-import-mappings/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void deleteMapping(@PathVariable UUID id) {
    mappingService.delete(id);
  }

  @GetMapping("/companies/{companyId}/attendance-imports")
  List<ImportBatchSummaryResponse> recentBatches(@PathVariable UUID companyId) {
    return importService.recentBatches(companyId);
  }

  @PostMapping(
      value = "/companies/{companyId}/attendance-imports",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  AttendanceImportResultResponse importFile(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "COLUMNS") ImportFormat format,
      @RequestParam(required = false) UUID mappingId,
      @RequestParam("file") MultipartFile file) {
    return importService.importFile(companyId, format, mappingId, file);
  }

  @GetMapping("/attendance-imports/{batchId}/machine-totals")
  List<MachineTotalResponse> machineTotals(@PathVariable UUID batchId) {
    return importService.machineTotals(batchId);
  }

  @PostMapping("/companies/{companyId}/attendance-code-links")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void linkAttendanceCode(
      @PathVariable UUID companyId, @Valid @RequestBody AttendanceCodeLinkRequest body) {
    importService.linkAttendanceCode(companyId, body.employeeId(), body.attendanceCode());
  }
}
