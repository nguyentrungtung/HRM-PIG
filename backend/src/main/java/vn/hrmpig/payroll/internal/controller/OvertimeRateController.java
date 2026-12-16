package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.OvertimeRatesRequest;
import vn.hrmpig.payroll.internal.dto.OvertimeRatesResponse;
import vn.hrmpig.payroll.internal.service.OvertimeRateService;

/** REST endpoints for company overtime multipliers (BR-27). */
@RestController
@RequestMapping("/api/v1")
class OvertimeRateController {

  private final OvertimeRateService service;

  OvertimeRateController(OvertimeRateService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/payroll-overtime-rates")
  OvertimeRatesResponse get(@PathVariable UUID companyId) {
    return service.get(companyId);
  }

  @PutMapping("/companies/{companyId}/payroll-overtime-rates")
  OvertimeRatesResponse update(
      @PathVariable UUID companyId, @Valid @RequestBody OvertimeRatesRequest request) {
    return service.update(companyId, request);
  }
}
