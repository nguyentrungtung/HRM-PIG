package vn.hrmpig.attendance.internal.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.MyAttendanceCalendarResponse;
import vn.hrmpig.attendance.internal.dto.PunchResponse;
import vn.hrmpig.attendance.internal.dto.TimesheetResponse;
import vn.hrmpig.attendance.internal.dto.WebPunchRequest;
import vn.hrmpig.attendance.internal.service.punch.MyAttendanceService;
import vn.hrmpig.attendance.internal.service.punch.WebPunchService;
import vn.hrmpig.attendance.internal.service.timesheet.TimesheetService;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** REST API for employee self-service web punch and monthly calendar (US-20). */
@RestController
@RequestMapping("/api/v1/attendance")
class AttendancePunchController {

  private final WebPunchService punchService;
  private final MyAttendanceService calendarService;
  private final TimesheetService timesheets;

  AttendancePunchController(
      WebPunchService punchService,
      MyAttendanceService calendarService,
      TimesheetService timesheets) {
    this.punchService = punchService;
    this.calendarService = calendarService;
    this.timesheets = timesheets;
  }

  @PostMapping("/punches")
  @ResponseStatus(HttpStatus.CREATED)
  PunchResponse punch(
      @Valid @RequestBody(required = false) WebPunchRequest body, HttpServletRequest request) {
    return punchService.punch(body, request.getRemoteAddr());
  }

  @GetMapping("/my-timesheets/{month}")
  TimesheetResponse myTimesheet(@PathVariable String month) {
    return timesheets.mine(TimesheetController.parse(month));
  }

  @GetMapping("/my-calendar")
  MyAttendanceCalendarResponse myCalendar(@RequestParam(required = false) String month) {
    YearMonth ym;
    try {
      ym =
          month == null || month.isBlank()
              ? YearMonth.now(ZoneId.of("Asia/Ho_Chi_Minh"))
              : YearMonth.parse(month);
    } catch (DateTimeParseException ex) {
      throw new BusinessException(
          CommonErrorCode.VALIDATION_FAILED, "Invalid month format, expected YYYY-MM");
    }
    return calendarService.myCalendar(ym);
  }
}
