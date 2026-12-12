package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.AttendanceLocationRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceLocationResponse;
import vn.hrmpig.attendance.internal.service.punch.AttendanceLocationService;

/** REST API for branch/unit attendance location rules (US-20, BR-18). */
@RestController
@RequestMapping("/api/v1")
class AttendanceLocationController {

  private final AttendanceLocationService service;

  AttendanceLocationController(AttendanceLocationService service) {
    this.service = service;
  }

  @GetMapping("/companies/{companyId}/attendance-locations")
  List<AttendanceLocationResponse> list(@PathVariable UUID companyId) {
    return service.list(companyId);
  }

  @PutMapping("/companies/{companyId}/attendance-locations/{unitId}")
  AttendanceLocationResponse upsert(
      @PathVariable UUID companyId,
      @PathVariable UUID unitId,
      @Valid @RequestBody AttendanceLocationRequest body) {
    return service.upsert(companyId, unitId, body);
  }

  @DeleteMapping("/attendance-locations/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  void delete(@PathVariable UUID id) {
    service.delete(id);
  }
}
