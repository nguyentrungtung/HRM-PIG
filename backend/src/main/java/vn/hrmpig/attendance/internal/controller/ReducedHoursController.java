package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.ReducedHoursRequest;
import vn.hrmpig.attendance.internal.dto.ReducedHoursResponse;
import vn.hrmpig.attendance.internal.service.timesheet.ReducedHoursService;

/** Legal reduced working hours (TASK-036 Q16). */
@RestController
@RequestMapping("/api/v1")
class ReducedHoursController {

  private final ReducedHoursService reducedHours;

  ReducedHoursController(ReducedHoursService reducedHours) {
    this.reducedHours = reducedHours;
  }

  @GetMapping("/companies/{companyId}/reduced-hours")
  List<ReducedHoursResponse> list(
      @PathVariable UUID companyId, @RequestParam(required = false) UUID employeeId) {
    return reducedHours.list(companyId, employeeId);
  }

  @PostMapping("/companies/{companyId}/reduced-hours")
  ResponseEntity<ReducedHoursResponse> create(
      @PathVariable UUID companyId, @Valid @RequestBody ReducedHoursRequest body) {
    ReducedHoursResponse created = reducedHours.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/reduced-hours/" + created.id()))
        .body(created);
  }

  @DeleteMapping("/reduced-hours/{id}")
  ResponseEntity<Void> delete(@PathVariable UUID id) {
    reducedHours.delete(id);
    return ResponseEntity.noContent().build();
  }
}
