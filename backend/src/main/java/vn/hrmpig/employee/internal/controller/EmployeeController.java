package vn.hrmpig.employee.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.EmployeeFilter;
import vn.hrmpig.employee.internal.dto.EmployeeListItem;
import vn.hrmpig.employee.internal.dto.EmployeeRequest;
import vn.hrmpig.employee.internal.dto.EmployeeResponse;
import vn.hrmpig.employee.internal.dto.EmployeeSaved;
import vn.hrmpig.employee.internal.dto.LeavingRequest;
import vn.hrmpig.employee.internal.service.EmployeeQueries;
import vn.hrmpig.employee.internal.service.EmployeeService;
import vn.hrmpig.shared.PageResponse;

/**
 * Employee records (US-02) and "my profile" (US-05); contract in docs/api/openapi.yaml. Rights and
 * data scope are checked per company in the services (TASK-017 Q2).
 */
@RestController
@RequestMapping("/api/v1/employees")
class EmployeeController {

  private final EmployeeService service;
  private final EmployeeQueries queries;

  EmployeeController(EmployeeService service, EmployeeQueries queries) {
    this.service = service;
    this.queries = queries;
  }

  @GetMapping
  PageResponse<EmployeeListItem> list(
      @ModelAttribute EmployeeFilter filter,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return queries.list(filter, page, size);
  }

  @PostMapping
  ResponseEntity<EmployeeSaved> create(@Valid @RequestBody EmployeeRequest body) {
    EmployeeSaved created = service.create(body);
    return ResponseEntity.created(URI.create("/api/v1/employees/" + created.id())).body(created);
  }

  @GetMapping("/me")
  EmployeeResponse me() {
    return queries.me();
  }

  @GetMapping("/{id}")
  EmployeeResponse get(@PathVariable UUID id) {
    return queries.get(id);
  }

  @PutMapping("/{id}")
  EmployeeSaved update(@PathVariable UUID id, @Valid @RequestBody EmployeeRequest body) {
    return service.update(id, body);
  }

  /** Records or moves the last working day (BR-41, TASK-023). */
  @PutMapping("/{id}/leaving")
  ResponseEntity<Void> recordLeaving(
      @PathVariable UUID id, @Valid @RequestBody LeavingRequest body) {
    service.recordLeaving(id, body);
    return ResponseEntity.noContent().build();
  }

  /** Withdraws a recorded leaving before it takes effect. */
  @DeleteMapping("/{id}/leaving")
  ResponseEntity<Void> cancelLeaving(@PathVariable UUID id) {
    service.cancelLeaving(id);
    return ResponseEntity.noContent().build();
  }
}
