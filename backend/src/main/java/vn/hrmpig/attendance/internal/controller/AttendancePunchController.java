package vn.hrmpig.attendance.internal.controller;

import jakarta.servlet.http.HttpServletRequest;
import java.time.YearMonth;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.MyAttendanceCalendarResponse;
import vn.hrmpig.attendance.internal.dto.PunchResponse;
import vn.hrmpig.attendance.internal.dto.WebPunchRequest;
import vn.hrmpig.attendance.internal.service.punch.MyAttendanceService;
import vn.hrmpig.attendance.internal.service.punch.WebPunchService;

/** REST API for employee self-service web punch and monthly calendar (US-20). */
@RestController
@RequestMapping("/api/v1/attendance")
class AttendancePunchController {

  private final WebPunchService punchService;
  private final MyAttendanceService calendarService;

  AttendancePunchController(WebPunchService punchService, MyAttendanceService calendarService) {
    this.punchService = punchService;
    this.calendarService = calendarService;
  }

  @PostMapping("/punches")
  @ResponseStatus(HttpStatus.CREATED)
  PunchResponse punch(
      @RequestBody(required = false) WebPunchRequest body, HttpServletRequest request) {
    return punchService.punch(body, resolveClientIp(request));
  }

  @GetMapping("/my-calendar")
  MyAttendanceCalendarResponse myCalendar(@RequestParam(required = false) String month) {
    YearMonth ym =
        month == null || month.isBlank()
            ? YearMonth.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"))
            : YearMonth.parse(month);
    return calendarService.myCalendar(ym);
  }

  private static String resolveClientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      int comma = forwarded.indexOf(',');
      return (comma >= 0 ? forwarded.substring(0, comma) : forwarded).strip();
    }
    return request.getRemoteAddr();
  }
}
