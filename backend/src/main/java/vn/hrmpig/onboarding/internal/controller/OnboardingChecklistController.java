package vn.hrmpig.onboarding.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.onboarding.internal.dto.AddChecklistItemRequest;
import vn.hrmpig.onboarding.internal.dto.AssignedItemResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistDetailResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistQuery;
import vn.hrmpig.onboarding.internal.dto.ChecklistSummaryResponse;
import vn.hrmpig.onboarding.internal.dto.CompleteChecklistItemRequest;
import vn.hrmpig.onboarding.internal.dto.SkipChecklistItemRequest;
import vn.hrmpig.onboarding.internal.service.OnboardingChecklistService;
import vn.hrmpig.onboarding.internal.service.OnboardingLifecycleService;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for employee onboarding/offboarding checklists (US-46, US-47). */
@RestController
@RequestMapping("/api/v1")
class OnboardingChecklistController {

  private final OnboardingChecklistService service;
  private final OnboardingLifecycleService lifecycle;

  OnboardingChecklistController(
      OnboardingChecklistService service, OnboardingLifecycleService lifecycle) {
    this.service = service;
    this.lifecycle = lifecycle;
  }

  @GetMapping("/companies/{companyId}/checklists")
  PageResponse<ChecklistSummaryResponse> list(@PathVariable UUID companyId, ChecklistQuery query) {
    return service.list(companyId, query.filter(), query.pageOrDefault(), query.sizeOrDefault());
  }

  @GetMapping("/companies/{companyId}/onboarding-items/mine")
  List<AssignedItemResponse> myPendingItems(@PathVariable UUID companyId) {
    return service.myPendingItems(companyId);
  }

  @GetMapping("/employees/{employeeId}/checklists")
  List<ChecklistDetailResponse> forEmployee(@PathVariable UUID employeeId) {
    return service.forEmployee(employeeId);
  }

  @GetMapping("/checklists/{id}")
  ChecklistDetailResponse get(@PathVariable UUID id) {
    return service.get(id);
  }

  @PostMapping("/checklists/{id}/items")
  @ResponseStatus(HttpStatus.CREATED)
  ChecklistDetailResponse addItem(
      @PathVariable UUID id, @Valid @RequestBody AddChecklistItemRequest request) {
    return service.addItem(id, request);
  }

  @PostMapping("/checklists/{id}/sync-assets")
  ChecklistDetailResponse syncAssets(@PathVariable UUID id) {
    return lifecycle.syncAssets(id);
  }

  @PostMapping("/checklists/{id}/items/{itemId}/complete")
  ChecklistDetailResponse completeItem(
      @PathVariable UUID id,
      @PathVariable UUID itemId,
      @Valid @RequestBody(required = false) CompleteChecklistItemRequest request) {
    return service.completeItem(id, itemId, request);
  }

  @PostMapping("/checklists/{id}/items/{itemId}/skip")
  ChecklistDetailResponse skipItem(
      @PathVariable UUID id,
      @PathVariable UUID itemId,
      @Valid @RequestBody SkipChecklistItemRequest request) {
    return service.skipItem(id, itemId, request);
  }

  @PostMapping("/checklists/{id}/close")
  ChecklistDetailResponse close(@PathVariable UUID id) {
    return service.close(id);
  }
}
