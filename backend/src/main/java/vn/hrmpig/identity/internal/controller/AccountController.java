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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.identity.IdentityPermissions;
import vn.hrmpig.identity.internal.dto.AccountRequest;
import vn.hrmpig.identity.internal.dto.AccountResponse;
import vn.hrmpig.identity.internal.dto.AssignmentDto;
import vn.hrmpig.identity.internal.service.AccountService;

/** Accounts and their roles (US-09); contract in docs/api/openapi.yaml (tag access). */
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

  private final AccountService accounts;

  AccountController(AccountService accounts) {
    this.accounts = accounts;
  }

  @GetMapping
  @PreAuthorize(IdentityPermissions.USERS_VIEW)
  List<AccountResponse> list(@RequestParam UUID companyId) {
    return accounts.list(companyId);
  }

  @PostMapping
  @PreAuthorize(IdentityPermissions.USERS_CREATE)
  ResponseEntity<AccountResponse> create(@Valid @RequestBody AccountRequest body) {
    AccountResponse created = accounts.create(body);
    return ResponseEntity.created(URI.create("/api/v1/accounts/" + created.id())).body(created);
  }

  @PutMapping("/{id}/companies/{companyId}/role")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  AccountResponse setRole(
      @PathVariable UUID id, @PathVariable UUID companyId, @Valid @RequestBody AssignmentDto body) {
    return accounts.setRole(id, companyId, body);
  }

  @DeleteMapping("/{id}/companies/{companyId}/role")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  ResponseEntity<Void> removeRole(@PathVariable UUID id, @PathVariable UUID companyId) {
    accounts.removeRole(id, companyId);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/lock")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  ResponseEntity<Void> lock(@PathVariable UUID id) {
    accounts.lock(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/unlock")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  ResponseEntity<Void> unlock(@PathVariable UUID id) {
    accounts.unlock(id);
    return ResponseEntity.noContent().build();
  }

  @PostMapping("/{id}/invitation")
  @PreAuthorize(IdentityPermissions.USERS_UPDATE)
  ResponseEntity<Void> invitation(@PathVariable UUID id) {
    accounts.resendInvitation(id);
    return ResponseEntity.noContent().build();
  }
}
