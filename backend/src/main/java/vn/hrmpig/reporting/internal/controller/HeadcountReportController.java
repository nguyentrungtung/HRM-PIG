package vn.hrmpig.reporting.internal.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.reporting.ReportingPermissions;
import vn.hrmpig.reporting.internal.dto.HeadcountReportResponse;
import vn.hrmpig.reporting.internal.dto.UnitHeadcountItemResponse;
import vn.hrmpig.reporting.internal.service.HeadcountExcelWriter;
import vn.hrmpig.reporting.internal.service.HeadcountReportService;
import vn.hrmpig.shared.excel.ExcelSheets;

/** Consolidated monthly headcount report, unit drill-down and Excel export (US-23). */
@RestController
@RequestMapping("/api/v1/reports/headcount")
class HeadcountReportController {

  private final HeadcountReportService service;
  private final HeadcountExcelWriter excelWriter;

  HeadcountReportController(HeadcountReportService service, HeadcountExcelWriter excelWriter) {
    this.service = service;
    this.excelWriter = excelWriter;
  }

  @GetMapping
  @PreAuthorize(ReportingPermissions.REPORTS_VIEW)
  HeadcountReportResponse report(
      @RequestParam(required = false) String month,
      @RequestParam(required = false) UUID companyId) {
    return service.report(month, companyId);
  }

  @GetMapping("/companies/{companyId}/units")
  @PreAuthorize(ReportingPermissions.REPORTS_VIEW)
  List<UnitHeadcountItemResponse> companyUnits(
      @PathVariable UUID companyId, @RequestParam(required = false) String month) {
    return service.companyUnits(companyId, month);
  }

  @GetMapping("/export")
  @PreAuthorize(ReportingPermissions.REPORTS_VIEW)
  ResponseEntity<byte[]> export(
      @RequestParam(required = false) String month,
      @RequestParam(required = false) UUID companyId) {
    HeadcountReportService.ExportBundle bundle = service.export(month, companyId);
    String filename = "bao-cao-nhan-su-" + bundle.report().month() + ".xlsx";
    return ExcelSheets.download(
        filename, excelWriter.write(bundle.report(), bundle.unitsByCompany()));
  }
}
