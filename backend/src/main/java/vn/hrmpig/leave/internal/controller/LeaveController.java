package vn.hrmpig.leave.internal.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.leave.internal.dto.LeaveAdjustmentRequest;
import vn.hrmpig.leave.internal.dto.LeaveAdjustmentResponse;
import vn.hrmpig.leave.internal.dto.LeaveBalanceResponse;
import vn.hrmpig.leave.internal.dto.LeavePolicyRequest;
import vn.hrmpig.leave.internal.dto.LeavePolicyResponse;
import vn.hrmpig.leave.internal.service.LeaveBalanceService;
import vn.hrmpig.leave.internal.service.LeavePolicyService;
import vn.hrmpig.shared.PageResponse;

/**
 * Annual-leave policy, employee balances and manual adjustments (US-18); contract in openapi.yaml.
 */
@RestController
@RequestMapping("/api/v1/companies/{companyId}")
class LeaveController {

  private final LeavePolicyService policies;
  private final LeaveBalanceService balances;

  LeaveController(LeavePolicyService policies, LeaveBalanceService balances) {
    this.policies = policies;
    this.balances = balances;
  }

  @GetMapping("/leave-policy")
  LeavePolicyResponse getPolicy(@PathVariable UUID companyId) {
    return policies.get(companyId);
  }

  @PutMapping("/leave-policy")
  LeavePolicyResponse updatePolicy(
      @PathVariable UUID companyId, @Valid @RequestBody LeavePolicyRequest body) {
    return policies.update(companyId, body);
  }

  @GetMapping("/leave-balances")
  PageResponse<LeaveBalanceResponse> listBalances(
      @PathVariable UUID companyId,
      @RequestParam(required = false) Integer year,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return balances.list(companyId, year, q, page, size);
  }

  @GetMapping("/leave-balances/{employeeId}/adjustments")
  List<LeaveAdjustmentResponse> listAdjustments(
      @PathVariable UUID companyId,
      @PathVariable UUID employeeId,
      @RequestParam(required = false) Integer year) {
    return balances.listAdjustments(companyId, employeeId, year);
  }

  @PostMapping("/leave-balances/{employeeId}/adjustments")
  ResponseEntity<LeaveBalanceResponse> adjust(
      @PathVariable UUID companyId,
      @PathVariable UUID employeeId,
      @Valid @RequestBody LeaveAdjustmentRequest body) {
    LeaveBalanceResponse updated = balances.adjust(companyId, employeeId, body);
    URI location =
        URI.create(
            "/api/v1/companies/"
                + companyId
                + "/leave-balances/"
                + employeeId
                + "/adjustments?year="
                + body.year());
    return ResponseEntity.created(location).body(updated);
  }
}
