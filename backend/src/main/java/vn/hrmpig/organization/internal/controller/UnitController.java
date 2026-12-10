package vn.hrmpig.organization.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.organization.OrganizationPermissions;
import vn.hrmpig.organization.internal.dto.MoveUnitRequest;
import vn.hrmpig.organization.internal.dto.UnitRequest;
import vn.hrmpig.organization.internal.dto.UnitResponse;
import vn.hrmpig.organization.internal.service.UnitService;

/** Unit tree of a company (US-01 AC4–AC7); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
@PreAuthorize(OrganizationPermissions.MANAGE)
class UnitController {

  private final UnitService units;

  UnitController(UnitService units) {
    this.units = units;
  }

  @GetMapping("/companies/{companyId}/units")
  @PreAuthorize(OrganizationPermissions.READ)
  List<UnitResponse> list(@PathVariable UUID companyId) {
    return units.list(companyId);
  }

  @PostMapping("/companies/{companyId}/units")
  ResponseEntity<UnitResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody UnitRequest body) {
    UnitResponse created = units.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/units/" + created.id())).body(created);
  }

  @PutMapping("/units/{id}")
  UnitResponse update(@PathVariable UUID id, @Valid @RequestBody UnitRequest body) {
    return units.update(id, body);
  }

  @PostMapping("/units/{id}/move")
  UnitResponse move(@PathVariable UUID id, @RequestBody MoveUnitRequest body) {
    return units.move(id, body.parentId());
  }

  @DeleteMapping("/units/{id}")
  ResponseEntity<Void> delete(@PathVariable UUID id) {
    units.delete(id);
    return ResponseEntity.noContent().build();
  }
}
