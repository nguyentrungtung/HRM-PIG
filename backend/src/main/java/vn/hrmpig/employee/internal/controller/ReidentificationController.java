package vn.hrmpig.employee.internal.controller;

import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.ReidentifyRequest;
import vn.hrmpig.employee.internal.dto.ReidentifyResponse;
import vn.hrmpig.employee.internal.service.ReidentificationService;
import vn.hrmpig.identity.IdentityPermissions;

/** Data-Admin-only re-identification endpoint (US-52 AC2/AC3, BR-43, SEC-18). */
@RestController
@RequestMapping("/api/v1/employees/reidentify")
class ReidentificationController {

  private final ReidentificationService service;

  ReidentificationController(ReidentificationService service) {
    this.service = service;
  }

  @PostMapping
  @PreAuthorize(IdentityPermissions.PRIVACY_REIDENTIFY)
  ResponseEntity<ReidentifyResponse> reidentify(@Valid @RequestBody ReidentifyRequest request) {
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(service.reidentify(request));
  }
}
