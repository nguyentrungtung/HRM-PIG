package vn.hrmpig.employee.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.AssignmentEndRequest;
import vn.hrmpig.employee.internal.dto.AssignmentResponse;
import vn.hrmpig.employee.internal.dto.ConcurrentPostRequest;
import vn.hrmpig.employee.internal.dto.TransferRequest;
import vn.hrmpig.employee.internal.service.assignment.AssignmentService;

/** Work history: transfers and concurrent posts (FR-05); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class AssignmentController {

  private final AssignmentService service;

  AssignmentController(AssignmentService service) {
    this.service = service;
  }

  @GetMapping("/employees/me/assignments")
  List<AssignmentResponse> mine() {
    return service.mine();
  }

  @GetMapping("/employees/{employeeId}/assignments")
  List<AssignmentResponse> list(@PathVariable UUID employeeId) {
    return service.list(employeeId);
  }

  @PostMapping("/employees/{employeeId}/transfers")
  ResponseEntity<AssignmentResponse> transfer(
      @PathVariable UUID employeeId, @Valid @RequestBody TransferRequest body) {
    return created(service.transfer(employeeId, body));
  }

  @PostMapping("/employees/{employeeId}/concurrent-posts")
  ResponseEntity<AssignmentResponse> addConcurrent(
      @PathVariable UUID employeeId, @Valid @RequestBody ConcurrentPostRequest body) {
    return created(service.addConcurrent(employeeId, body));
  }

  @PutMapping("/assignments/{id}")
  AssignmentResponse end(@PathVariable UUID id, @Valid @RequestBody AssignmentEndRequest body) {
    return service.endConcurrent(id, body);
  }

  @DeleteMapping("/assignments/{id}")
  ResponseEntity<Void> cancel(@PathVariable UUID id) {
    service.cancel(id);
    return ResponseEntity.noContent().build();
  }

  private static ResponseEntity<AssignmentResponse> created(AssignmentResponse row) {
    return ResponseEntity.created(URI.create("/api/v1/assignments/" + row.id())).body(row);
  }
}
