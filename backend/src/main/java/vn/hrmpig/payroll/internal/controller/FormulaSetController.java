package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.DryRunRequest;
import vn.hrmpig.payroll.internal.dto.DryRunResponse;
import vn.hrmpig.payroll.internal.dto.FormulaSetResponse;
import vn.hrmpig.payroll.internal.dto.FormulaSetSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollEmployeeOption;
import vn.hrmpig.payroll.internal.dto.SaveFormulaSetRequest;
import vn.hrmpig.payroll.internal.dto.SystemVariableResponse;
import vn.hrmpig.payroll.internal.service.DryRunService;
import vn.hrmpig.payroll.internal.service.FormulaSetService;
import vn.hrmpig.payroll.internal.service.PayrollEmployeeLookupService;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for payroll system variables, formula versions, and dry-run (US-30, US-31). */
@RestController
@RequestMapping("/api/v1")
class FormulaSetController {

  private final FormulaSetService formulaSets;
  private final DryRunService dryRunService;
  private final PayrollEmployeeLookupService employeeLookup;

  FormulaSetController(
      FormulaSetService formulaSets,
      DryRunService dryRunService,
      PayrollEmployeeLookupService employeeLookup) {
    this.formulaSets = formulaSets;
    this.dryRunService = dryRunService;
    this.employeeLookup = employeeLookup;
  }

  @GetMapping("/companies/{companyId}/payroll-employees")
  List<PayrollEmployeeOption> listEmployees(
      @PathVariable UUID companyId, @RequestParam(required = false) String q) {
    return employeeLookup.search(companyId, q);
  }

  @GetMapping("/companies/{companyId}/payroll-variables")
  List<SystemVariableResponse> listVariables(@PathVariable UUID companyId) {
    return formulaSets.listSystemVariables(companyId);
  }

  @GetMapping("/companies/{companyId}/payroll-formula-sets")
  PageResponse<FormulaSetSummaryResponse> listVersions(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    int safeSize = Math.min(Math.max(size, 1), PageResponse.MAX_SIZE);
    return formulaSets.listVersions(companyId, PageRequest.of(Math.max(page, 0), safeSize));
  }

  @GetMapping("/companies/{companyId}/payroll-formula-sets/active")
  FormulaSetResponse getActive(@PathVariable UUID companyId) {
    return formulaSets.getActive(companyId);
  }

  @GetMapping("/companies/{companyId}/payroll-formula-sets/{formulaSetId}")
  FormulaSetResponse getVersion(@PathVariable UUID companyId, @PathVariable UUID formulaSetId) {
    return formulaSets.getVersion(companyId, formulaSetId);
  }

  @PostMapping("/companies/{companyId}/payroll-formula-sets")
  ResponseEntity<FormulaSetResponse> saveNewVersion(
      @PathVariable UUID companyId, @Valid @RequestBody SaveFormulaSetRequest request) {
    FormulaSetResponse saved = formulaSets.saveNewVersion(companyId, request);
    URI location =
        URI.create("/api/v1/companies/" + companyId + "/payroll-formula-sets/" + saved.id());
    return ResponseEntity.created(location).body(saved);
  }

  @PostMapping("/companies/{companyId}/payroll-formula-sets/{formulaSetId}/restore")
  ResponseEntity<FormulaSetResponse> restoreVersion(
      @PathVariable UUID companyId, @PathVariable UUID formulaSetId) {
    FormulaSetResponse restored = formulaSets.restoreVersion(companyId, formulaSetId);
    URI location =
        URI.create("/api/v1/companies/" + companyId + "/payroll-formula-sets/" + restored.id());
    return ResponseEntity.created(location).body(restored);
  }

  @PostMapping("/companies/{companyId}/payroll-formula-sets/dry-run")
  DryRunResponse dryRun(@PathVariable UUID companyId, @Valid @RequestBody DryRunRequest request) {
    return dryRunService.dryRun(companyId, request);
  }
}
