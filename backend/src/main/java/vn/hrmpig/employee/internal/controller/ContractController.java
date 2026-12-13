package vn.hrmpig.employee.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.ContractRequest;
import vn.hrmpig.employee.internal.dto.ContractResponse;
import vn.hrmpig.employee.internal.dto.ExpiringContractResponse;
import vn.hrmpig.employee.internal.dto.TerminationRequest;
import vn.hrmpig.employee.internal.service.contract.ContractExpiryService;
import vn.hrmpig.employee.internal.service.contract.ContractService;

/** Labour contracts (US-07); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class ContractController {

  private final ContractService service;
  private final ContractExpiryService expiry;

  ContractController(ContractService service, ContractExpiryService expiry) {
    this.service = service;
    this.expiry = expiry;
  }

  @GetMapping("/employees/me/contracts")
  List<ContractResponse> mine() {
    return service.mine();
  }

  @GetMapping("/employees/{employeeId}/contracts")
  List<ContractResponse> list(@PathVariable UUID employeeId) {
    return service.list(employeeId);
  }

  @PostMapping("/employees/{employeeId}/contracts")
  ResponseEntity<ContractResponse> add(
      @PathVariable UUID employeeId, @Valid @RequestBody ContractRequest body) {
    ContractResponse created = service.add(employeeId, body);
    return ResponseEntity.created(URI.create("/api/v1/contracts/" + created.id())).body(created);
  }

  @PutMapping("/contracts/{id}")
  ContractResponse update(@PathVariable UUID id, @Valid @RequestBody ContractRequest body) {
    return service.update(id, body);
  }

  @PostMapping("/contracts/{id}/termination")
  ContractResponse terminate(@PathVariable UUID id, @Valid @RequestBody TerminationRequest body) {
    return service.terminate(id, body);
  }

  @GetMapping("/contracts/expiring")
  List<ExpiringContractResponse> expiring(
      @RequestParam UUID companyId, @RequestParam(defaultValue = "30") int days) {
    return expiry.listExpiring(companyId, days);
  }
}
