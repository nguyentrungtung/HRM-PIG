package vn.hrmpig.reporting.internal.controller;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.reporting.ReportingPermissions;
import vn.hrmpig.reporting.internal.dto.AuditLogItemResponse;
import vn.hrmpig.reporting.internal.dto.AuditLogQuery;
import vn.hrmpig.reporting.internal.service.AuditLogExcelWriter;
import vn.hrmpig.reporting.internal.service.AuditLogQueryService;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.excel.ExcelSheets;

/** Search and export access/change audit logs (US-51, BR-42). */
@RestController
@RequestMapping("/api/v1/audit-logs")
class AuditLogController {

  private final AuditLogQueryService service;
  private final AuditLogExcelWriter excelWriter;

  AuditLogController(AuditLogQueryService service, AuditLogExcelWriter excelWriter) {
    this.service = service;
    this.excelWriter = excelWriter;
  }

  @GetMapping
  @PreAuthorize(ReportingPermissions.AUDIT_LOGS_VIEW)
  PageResponse<AuditLogItemResponse> search(
      AuditLogQuery query,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.search(query, page, size);
  }

  @GetMapping("/export")
  @PreAuthorize(ReportingPermissions.AUDIT_LOGS_VIEW)
  ResponseEntity<byte[]> export(AuditLogQuery query) {
    List<AuditLogItemResponse> rows = service.export(query);
    return ExcelSheets.download("nhat-ky-truy-cap.xlsx", excelWriter.write(rows));
  }
}
