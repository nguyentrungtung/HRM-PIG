package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.ApplyLeaveRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetCloseRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetDayEditRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetReopenRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetVersionResponse;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetCloser;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayEditor;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetExporter;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetService;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** The monthly timesheet (TASK-036 §3 E). */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/timesheets/{month}")
class TimesheetController {

  private static final MediaType XLSX =
      MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  private final TimesheetService timesheets;
  private final TimesheetDayEditor editor;
  private final TimesheetCloser closer;
  private final TimesheetExporter exporter;

  TimesheetController(
      TimesheetService timesheets,
      TimesheetDayEditor editor,
      TimesheetCloser closer,
      TimesheetExporter exporter) {
    this.timesheets = timesheets;
    this.editor = editor;
    this.closer = closer;
    this.exporter = exporter;
  }

  @GetMapping
  TimesheetResponse get(@PathVariable UUID companyId, @PathVariable String month) {
    return timesheets.get(companyId, parse(month));
  }

  @GetMapping("/export")
  ResponseEntity<byte[]> export(@PathVariable UUID companyId, @PathVariable String month) {
    YearMonth ym = parse(month);
    return ResponseEntity.ok()
        .contentType(XLSX)
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(TimesheetExporter.fileName(ym), StandardCharsets.UTF_8)
                .build()
                .toString())
        .body(exporter.export(companyId, ym));
  }

  @PostMapping("/recompute")
  TimesheetResponse recompute(@PathVariable UUID companyId, @PathVariable String month) {
    return timesheets.recompute(companyId, parse(month));
  }

  @PostMapping("/preview")
  TimesheetResponse preview(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @Valid @RequestBody AttendanceRuleRequest body) {
    return timesheets.preview(companyId, parse(month), body);
  }

  @PutMapping("/days/{employeeId}/{date}")
  TimesheetRowResponse edit(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @PathVariable UUID employeeId,
      @PathVariable LocalDate date,
      @Valid @RequestBody TimesheetDayEditRequest body) {
    return editor.edit(companyId, parse(month), employeeId, date, body);
  }

  @DeleteMapping("/days/{employeeId}/{date}")
  TimesheetRowResponse clear(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @PathVariable UUID employeeId,
      @PathVariable LocalDate date) {
    return editor.clear(companyId, parse(month), employeeId, date);
  }

  @PutMapping("/days/{employeeId}/{date}/apply-leave")
  TimesheetRowResponse applyLeave(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @PathVariable UUID employeeId,
      @PathVariable LocalDate date,
      @RequestBody ApplyLeaveRequest body) {
    return editor.applyLeave(companyId, parse(month), employeeId, date, body.apply());
  }

  @PostMapping("/close")
  TimesheetResponse close(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @Valid @RequestBody(required = false) TimesheetCloseRequest body) {
    return closer.close(companyId, parse(month), body);
  }

  @PostMapping("/reopen")
  TimesheetResponse reopen(
      @PathVariable UUID companyId,
      @PathVariable String month,
      @Valid @RequestBody TimesheetReopenRequest body) {
    return closer.reopen(companyId, parse(month), body);
  }

  @GetMapping("/versions")
  List<TimesheetVersionResponse> versions(
      @PathVariable UUID companyId, @PathVariable String month) {
    return closer.versions(companyId, parse(month));
  }

  @GetMapping("/versions/{number}")
  TimesheetVersionResponse version(
      @PathVariable UUID companyId, @PathVariable String month, @PathVariable int number) {
    return closer.version(companyId, parse(month), number);
  }

  /** Parses YYYY-MM, or answers 400. */
  static YearMonth parse(String month) {
    try {
      return YearMonth.parse(month);
    } catch (DateTimeParseException ex) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Invalid month format, expected YYYY-MM");
    }
  }
}
