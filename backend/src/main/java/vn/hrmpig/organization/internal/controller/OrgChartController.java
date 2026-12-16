package vn.hrmpig.organization.internal.controller;

import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.organization.OrganizationPermissions;
import vn.hrmpig.organization.internal.dto.OrgChartResponse;
import vn.hrmpig.organization.internal.service.OrgChartService;

/** Group-wide visual organization chart (US-29, BR-25); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1/org-chart")
@PreAuthorize(OrganizationPermissions.READ)
class OrgChartController {

  private final OrgChartService orgChart;

  OrgChartController(OrgChartService orgChart) {
    this.orgChart = orgChart;
  }

  @GetMapping
  OrgChartResponse get(@RequestParam(required = false) UUID companyId) {
    return orgChart.get(companyId);
  }
}
