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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.HolidayRequest;
import vn.hrmpig.attendance.internal.dto.HolidayResponse;
import vn.hrmpig.attendance.internal.dto.ShiftAssignmentRequest;
import vn.hrmpig.attendance.internal.dto.ShiftAssignmentResponse;
import vn.hrmpig.attendance.internal.dto.ShiftRequest;
import vn.hrmpig.attendance.internal.dto.ShiftResponse;
import vn.hrmpig.attendance.internal.dto.WorkScheduleRequest;
import vn.hrmpig.attendance.internal.dto.WorkScheduleResponse;
import vn.hrmpig.attendance.internal.service.ShiftAssignmentService;
import vn.hrmpig.attendance.internal.service.ShiftService;
import vn.hrmpig.attendance.internal.service.WorkScheduleService;
import vn.hrmpig.shared.PageResponse;

/** Shifts, weekly days off, holidays and shift assignments (US-19); contract in openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class AttendanceScheduleController {

  private final ShiftService shifts;
  private final WorkScheduleService schedules;
  private final ShiftAssignmentService assignments;

  AttendanceScheduleController(
      ShiftService shifts, WorkScheduleService schedules, ShiftAssignmentService assignments) {
    this.shifts = shifts;
    this.schedules = schedules;
    this.assignments = assignments;
  }

  @GetMapping("/companies/{companyId}/shifts")
  List<ShiftResponse> listShifts(@PathVariable UUID companyId) {
    return shifts.list(companyId);
  }

  @PostMapping("/companies/{companyId}/shifts")
  ResponseEntity<ShiftResponse> createShift(
      @PathVariable UUID companyId, @Valid @RequestBody ShiftRequest body) {
    ShiftResponse created = shifts.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/shifts/" + created.id())).body(created);
  }

  @PutMapping("/shifts/{id}")
  ShiftResponse updateShift(@PathVariable UUID id, @Valid @RequestBody ShiftRequest body) {
    return shifts.update(id, body);
  }

  @DeleteMapping("/shifts/{id}")
  ResponseEntity<Void> deleteShift(@PathVariable UUID id) {
    shifts.delete(id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/companies/{companyId}/work-schedule")
  WorkScheduleResponse getWorkSchedule(
      @PathVariable UUID companyId,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) Integer month) {
    return schedules.getSchedule(companyId, year, month);
  }

  @PutMapping("/companies/{companyId}/work-schedule")
  WorkScheduleResponse updateWorkSchedule(
      @PathVariable UUID companyId, @Valid @RequestBody WorkScheduleRequest body) {
    return schedules.updateSchedule(companyId, body);
  }

  @GetMapping("/companies/{companyId}/holidays")
  List<HolidayResponse> listHolidays(
      @PathVariable UUID companyId, @RequestParam(required = false) Integer year) {
    return schedules.listHolidays(companyId, year);
  }

  @PostMapping("/companies/{companyId}/holidays")
  ResponseEntity<HolidayResponse> createHoliday(
      @PathVariable UUID companyId, @Valid @RequestBody HolidayRequest body) {
    HolidayResponse created = schedules.createHoliday(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/holidays/" + created.id())).body(created);
  }

  @PutMapping("/holidays/{id}")
  HolidayResponse updateHoliday(@PathVariable UUID id, @Valid @RequestBody HolidayRequest body) {
    return schedules.updateHoliday(id, body);
  }

  @DeleteMapping("/holidays/{id}")
  ResponseEntity<Void> deleteHoliday(@PathVariable UUID id) {
    schedules.deleteHoliday(id);
    return ResponseEntity.noContent().build();
  }

  @GetMapping("/companies/{companyId}/shift-assignments")
  PageResponse<ShiftAssignmentResponse> listAssignments(
      @PathVariable UUID companyId,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return assignments.list(companyId, page, size);
  }

  @PostMapping("/companies/{companyId}/shift-assignments")
  ResponseEntity<ShiftAssignmentResponse> createAssignment(
      @PathVariable UUID companyId, @Valid @RequestBody ShiftAssignmentRequest body) {
    ShiftAssignmentResponse created = assignments.create(companyId, body);
    return ResponseEntity.created(URI.create("/api/v1/shift-assignments/" + created.id()))
        .body(created);
  }

  @PutMapping("/shift-assignments/{id}")
  ShiftAssignmentResponse updateAssignment(
      @PathVariable UUID id, @Valid @RequestBody ShiftAssignmentRequest body) {
    return assignments.update(id, body);
  }

  @DeleteMapping("/shift-assignments/{id}")
  ResponseEntity<Void> deleteAssignment(@PathVariable UUID id) {
    assignments.delete(id);
    return ResponseEntity.noContent().build();
  }
}
