package vn.hrmpig.identity.internal.controller;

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
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.identity.internal.dto.RoleRequest;
import vn.hrmpig.identity.internal.dto.RoleResponse;
import vn.hrmpig.identity.internal.service.RoleService;

/** Roles of a company (US-08); contract in docs/api/openapi.yaml (tag access). */
@RestController
@RequestMapping("/api/v1")
class RoleController {

  private final RoleService roles;

  RoleController(RoleService roles) {
    this.roles = roles;
  }

  @GetMapping("/companies/{companyId}/roles")
  @PreAuthorize(IdentityPermissions.USERS_VIEW)
  List<RoleResponse> list(@PathVariable UUID companyId) {
    return roles.list(companyId);
  }

  @PostMapping("/companies/{companyId}/roles")
  @PreAuthorize(IdentityPermissions.USERS_CREATE)
  ResponseEntity<RoleResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody RoleRequest body) {
    RoleResponse created = roles.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/roles/" + created.id())).body(created);
  }

  @PutMapping("/roles/{id}")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  RoleResponse update(@PathVariable UUID id, @Valid @RequestBody RoleRequest body) {
    return roles.update(id, body);
  }

  @DeleteMapping("/roles/{id}")
  @PreAuthorize(IdentityPermissions.USERS_DELETE)
  ResponseEntity<Void> delete(@PathVariable UUID id) {
    roles.delete(id);
    return ResponseEntity.noContent().build();
  }
}
