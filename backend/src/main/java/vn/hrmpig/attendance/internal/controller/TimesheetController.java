package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.UUID;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetDayEditRequest;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetRowResponse;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetDayEditor;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetService;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** The monthly timesheet (TASK-036 §3 E). */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/timesheets/{month}")
class TimesheetController {

  private final TimesheetService timesheets;
  private final TimesheetDayEditor editor;

  TimesheetController(TimesheetService timesheets, TimesheetDayEditor editor) {
    this.timesheets = timesheets;
    this.editor = editor;
  }

  @GetMapping
  TimesheetResponse get(@PathVariable UUID companyId, @PathVariable String month) {
    return timesheets.get(companyId, parse(month));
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

  private static YearMonth parse(String month) {
    try {
      return YearMonth.parse(month);
    } catch (DateTimeParseException ex) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Invalid month format, expected YYYY-MM");
    }
  }
}
