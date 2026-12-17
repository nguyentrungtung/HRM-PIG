package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.BankExportTemplateResponse;
import vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.SaveBankTemplateRequest;
import vn.hrmpig.payroll.internal.service.BankExportTemplateService;

/** REST endpoints for per-company flexible bank payout Excel templates (US-35, Q1). */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/payroll-bank-templates")
public class BankExportTemplateController {

  private final BankExportTemplateService service;

  BankExportTemplateController(BankExportTemplateService service) {
    this.service = service;
  }

  /** Lists bank export templates of {@code companyId}. */
  @GetMapping
  public List<BankExportTemplateResponse> list(@PathVariable UUID companyId) {
    return service.list(companyId);
  }

  /** Creates a new bank export template. */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public BankExportTemplateResponse create(
      @PathVariable UUID companyId, @Valid @RequestBody SaveBankTemplateRequest request) {
    return service.create(companyId, request);
  }

  /** Updates an existing bank export template. */
  @PutMapping("/{templateId}")
  public BankExportTemplateResponse update(
      @PathVariable UUID companyId,
      @PathVariable UUID templateId,
      @Valid @RequestBody SaveBankTemplateRequest request) {
    return service.update(companyId, templateId, request);
  }

  /** Deletes a bank export template. */
  @DeleteMapping("/{templateId}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(@PathVariable UUID companyId, @PathVariable UUID templateId) {
    service.delete(companyId, templateId);
  }
}
