package vn.hrmpig.reporting.internal.controller;

import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.reporting.ReportingPermissions;
import vn.hrmpig.reporting.internal.dto.HrDashboardResponse;
import vn.hrmpig.reporting.internal.service.HrDashboardService;

/** Scoped HR dashboard metrics and operational widgets (US-48, UC-29). */
@RestController
@RequestMapping("/api/v1/reports/dashboard")
class HrDashboardController {

  private final HrDashboardService service;

  HrDashboardController(HrDashboardService service) {
    this.service = service;
  }

  @GetMapping
  @PreAuthorize(ReportingPermissions.REPORTS_VIEW)
  HrDashboardResponse dashboard(
      @RequestParam(required = false) String month,
      @RequestParam(required = false) UUID companyId,
      @RequestParam(required = false) UUID unitId) {
    return service.dashboard(month, companyId, unitId);
  }
}
