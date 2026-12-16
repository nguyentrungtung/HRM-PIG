package vn.hrmpig.workflow.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.workflow.internal.dto.CreateDelegationRequest;
import vn.hrmpig.workflow.internal.dto.DelegationListResponse;
import vn.hrmpig.workflow.internal.dto.DelegationResponse;
import vn.hrmpig.workflow.internal.service.DelegationService;

/** Approval delegations (US-15); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class DelegationController {

  private final DelegationService service;

  DelegationController(DelegationService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/delegations")
  DelegationListResponse list(@PathVariable UUID companyId) {
    return service.list(companyId);
  }

  @PostMapping("/companies/{companyId}/delegations")
  ResponseEntity<DelegationResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody CreateDelegationRequest body) {
    DelegationResponse created = service.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/delegations/" + created.id())).body(created);
  }

  @PostMapping("/delegations/{id}/revoke")
  DelegationResponse revoke(@PathVariable UUID id) {
    return service.revoke(id);
  }
}
