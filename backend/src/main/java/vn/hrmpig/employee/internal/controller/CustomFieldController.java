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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.employee.internal.dto.CustomFieldRequest;
import vn.hrmpig.employee.internal.dto.CustomFieldResponse;
import vn.hrmpig.employee.internal.service.custom.CustomFieldService;

/** Custom fields of employee records (US-03); contract in docs/api/openapi.yaml. */
@RestController
@RequestMapping("/api/v1/employees")
class CustomFieldController {

  private final CustomFieldService service;

  CustomFieldController(CustomFieldService service) {
    this.service = service;
  }

  @GetMapping("/custom-fields")
  List<CustomFieldResponse> list(@RequestParam UUID companyId) {
    return service.list(companyId);
  }

  @GetMapping("/me/custom-fields")
  List<CustomFieldResponse> mine() {
    return service.mine();
  }

  @PostMapping("/custom-fields")
  ResponseEntity<CustomFieldResponse> add(@Valid @RequestBody CustomFieldRequest body) {
    CustomFieldResponse created = service.add(body);
    return ResponseEntity.created(URI.create("/api/v1/employees/custom-fields/" + created.id()))
        .body(created);
  }

  @PutMapping("/custom-fields/{id}")
  CustomFieldResponse update(@PathVariable UUID id, @Valid @RequestBody CustomFieldRequest body) {
    return service.update(id, body);
  }

  @DeleteMapping("/custom-fields/{id}")
  ResponseEntity<Void> hide(@PathVariable UUID id) {
    service.hide(id);
    return ResponseEntity.noContent().build();
  }
}
