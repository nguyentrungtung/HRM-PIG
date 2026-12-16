package vn.hrmpig.employee.internal.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.PrivacySettingsRequest;
import vn.hrmpig.employee.internal.dto.PrivacySettingsResponse;
import vn.hrmpig.employee.internal.service.PrivacySettingsService;

/** Company privacy retention settings endpoints (US-52, BR-43). */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/privacy-settings")
class PrivacySettingsController {

  private final PrivacySettingsService service;

  PrivacySettingsController(PrivacySettingsService service) {
    this.service = service;
  }

  @GetMapping
  PrivacySettingsResponse get(@PathVariable UUID companyId) {
    return service.get(companyId);
  }

  @PutMapping
  PrivacySettingsResponse update(
      @PathVariable UUID companyId, @Valid @RequestBody PrivacySettingsRequest request) {
    return service.update(companyId, request);
  }
}
