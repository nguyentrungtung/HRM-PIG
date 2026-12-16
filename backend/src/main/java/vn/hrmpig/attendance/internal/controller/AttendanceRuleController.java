package vn.hrmpig.attendance.internal.controller;

import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceRuleResponse;
import vn.hrmpig.attendance.internal.service.timesheet.AttendanceRuleService;

/** The timesheet rule of a company (TASK-036 §3 B); contract in openapi.yaml. */
@RestController
@RequestMapping("/api/v1")
class AttendanceRuleController {

  private final AttendanceRuleService rules;

  AttendanceRuleController(AttendanceRuleService rules) {
    this.rules = rules;
  }

  @GetMapping("/companies/{companyId}/attendance-rule")
  AttendanceRuleResponse getRule(@PathVariable UUID companyId) {
    return rules.get(companyId);
  }

  @PutMapping("/companies/{companyId}/attendance-rule")
  AttendanceRuleResponse updateRule(
      @PathVariable UUID companyId, @Valid @RequestBody AttendanceRuleRequest body) {
    return rules.update(companyId, body);
  }
}
