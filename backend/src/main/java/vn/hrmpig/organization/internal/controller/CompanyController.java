package vn.hrmpig.organization.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.organization.OrganizationPermissions;
import vn.hrmpig.organization.internal.dto.CompanyRequest;
import vn.hrmpig.organization.internal.dto.CompanyResponse;
import vn.hrmpig.organization.internal.service.CompanyService;

/** Companies of the group (US-01 AC3); contract in docs/api/openapi.yaml (tag organization). */
@RestController
@RequestMapping("/api/v1/companies")
@PreAuthorize(OrganizationPermissions.MANAGE)
class CompanyController {

  private final CompanyService companies;

  CompanyController(CompanyService companies) {
    this.companies = companies;
  }

  @GetMapping
  @PreAuthorize(OrganizationPermissions.READ)
  List<CompanyResponse> list() {
    return companies.list();
  }

  @GetMapping("/{id}")
  @PreAuthorize(OrganizationPermissions.READ)
  CompanyResponse get(@PathVariable UUID id) {
    return companies.get(id);
  }

  @PostMapping
  ResponseEntity<CompanyResponse> create(@Valid @RequestBody CompanyRequest body) {
    CompanyResponse created = companies.create(body);
    return ResponseEntity.created(URI.create("/api/v1/companies/" + created.id())).body(created);
  }

  @PutMapping("/{id}")
  CompanyResponse update(@PathVariable UUID id, @Valid @RequestBody CompanyRequest body) {
    return companies.update(id, body);
  }
}
