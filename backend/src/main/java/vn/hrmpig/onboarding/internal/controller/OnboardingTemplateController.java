package vn.hrmpig.onboarding.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.dto.AssigneeOptionsResponse;
import vn.hrmpig.onboarding.internal.dto.TemplateRequest;
import vn.hrmpig.onboarding.internal.dto.TemplateResponse;
import vn.hrmpig.onboarding.internal.service.OnboardingTemplateService;

/** REST endpoints for onboarding/offboarding checklist templates (US-46). */
@RestController
@RequestMapping("/api/v1")
class OnboardingTemplateController {

  private final OnboardingTemplateService service;

  OnboardingTemplateController(OnboardingTemplateService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/onboarding-assignees")
  AssigneeOptionsResponse assigneeOptions(@PathVariable UUID companyId) {
    return service.assigneeOptions(companyId);
  }

  @GetMapping("/companies/{companyId}/onboarding-templates")
  List<TemplateResponse> list(
      @PathVariable UUID companyId,
      @RequestParam(required = false) ChecklistKind kind,
      @RequestParam(defaultValue = "false") boolean includeInactive) {
    return service.list(companyId, kind, includeInactive);
  }

  @PostMapping("/companies/{companyId}/onboarding-templates")
  @ResponseStatus(HttpStatus.CREATED)
  TemplateResponse create(
      @PathVariable UUID companyId, @Valid @RequestBody TemplateRequest request) {
    return service.create(companyId, request);
  }

  @GetMapping("/onboarding-templates/{id}")
  TemplateResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PutMapping("/onboarding-templates/{id}")
  TemplateResponse update(@PathVariable UUID id, @Valid @RequestBody TemplateRequest request) {
    return service.update(id, request);
  }
}
