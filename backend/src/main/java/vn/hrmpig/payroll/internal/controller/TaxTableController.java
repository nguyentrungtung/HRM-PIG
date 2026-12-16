package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
import vn.hrmpig.payroll.internal.dto.EffectiveTaxTablesResponse;
import vn.hrmpig.payroll.internal.dto.TaxTableRequest;
import vn.hrmpig.payroll.internal.dto.TaxTableResponse;
import vn.hrmpig.payroll.internal.dto.TaxTableType;
import vn.hrmpig.payroll.internal.service.TaxTableService;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** REST endpoints for effective-dated insurance, PIT, and family deduction tables (US-32). */
@RestController
@RequestMapping("/api/v1")
class TaxTableController {

  private final TaxTableService service;

  TaxTableController(TaxTableService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/payroll-tax-tables")
  List<TaxTableResponse> list(
      @PathVariable UUID companyId, @RequestParam(required = false) TaxTableType tableType) {
    return service.list(companyId, tableType);
  }

  @GetMapping("/companies/{companyId}/payroll-tax-tables/effective")
  EffectiveTaxTablesResponse effective(@PathVariable UUID companyId, @RequestParam String month) {
    return service.effectiveForMonth(companyId, parseMonth(month));
  }

  private static YearMonth parseMonth(String month) {
    try {
      return YearMonth.parse(month);
    } catch (DateTimeParseException ex) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Invalid month format, expected YYYY-MM");
    }
  }

  @PostMapping("/companies/{companyId}/payroll-tax-tables")
  ResponseEntity<TaxTableResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody TaxTableRequest request) {
    TaxTableResponse created = service.create(companyId, request);
    URI location =
        URI.create("/api/v1/companies/" + companyId + "/payroll-tax-tables/" + created.id());
    return ResponseEntity.created(location).body(created);
  }

  @PutMapping("/companies/{companyId}/payroll-tax-tables/{tableId}")
  TaxTableResponse update(
      @PathVariable UUID companyId,
      @PathVariable UUID tableId,
      @Valid @RequestBody TaxTableRequest request) {
    return service.update(companyId, tableId, request);
  }

  @DeleteMapping("/companies/{companyId}/payroll-tax-tables/{tableId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID companyId, @PathVariable UUID tableId) {
    service.delete(companyId, tableId);
  }
}
