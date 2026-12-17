package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.CreatePayrollRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.ReopenRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.RunActionRequest;
import vn.hrmpig.payroll.internal.service.PayrollRunService;
import vn.hrmpig.shared.PageResponse;

/** REST endpoints for company payroll runs and HR payslip review (US-34, US-35, UC-20). */
@RestController
@RequestMapping("/api/v1/companies/{companyId}/payroll-runs")
public class PayrollRunController {

  private final PayrollRunService service;

  PayrollRunController(PayrollRunService service) {
    this.service = service;
  }

  /** Lists monthly payroll runs of {@code companyId}. */
  @GetMapping
  public List<PayrollRunSummaryResponse> list(@PathVariable UUID companyId) {
    return service.list(companyId);
  }

  /** Creates a new payroll run from a closed timesheet and queues background calculation. */
  @PostMapping
  @ResponseStatus(HttpStatus.ACCEPTED)
  public PayrollRunDetailResponse create(
      @PathVariable UUID companyId, @Valid @RequestBody CreatePayrollRunRequest request) {
    return service.create(companyId, request);
  }

  /** Reads full detail, calculation progress, and workflow timeline of one payroll run. */
  @GetMapping("/{runId}")
  public PayrollRunDetailResponse get(@PathVariable UUID companyId, @PathVariable UUID runId) {
    return service.get(companyId, runId);
  }

  /** Lists paginated employee payslips inside {@code runId}. */
  @GetMapping("/{runId}/payslips")
  public PageResponse<PayslipSummaryResponse> listPayslips(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.listPayslips(companyId, runId, q, page, size);
  }

  /** Reads one employee's detailed payslip breakdown inside {@code runId}. */
  @GetMapping("/{runId}/payslips/{payslipId}")
  public PayslipDetailResponse getPayslip(
      @PathVariable UUID companyId, @PathVariable UUID runId, @PathVariable UUID payslipId) {
    return service.getPayslip(companyId, runId, payslipId);
  }

  /** Re-runs asynchronous calculation for a {@code DRAFT} payroll run. */
  @PostMapping("/{runId}/recalculate")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public PayrollRunDetailResponse recalculate(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.recalculate(companyId, runId, request);
  }

  /** Submits a ready {@code DRAFT} payroll run through the {@code PAYROLL_RUN} workflow route. */
  @PostMapping("/{runId}/submit")
  public PayrollRunDetailResponse submit(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.submit(companyId, runId, request);
  }

  /** Withdraws a {@code PENDING_APPROVAL} payroll run back to {@code DRAFT}. */
  @PostMapping("/{runId}/withdraw")
  public PayrollRunDetailResponse withdraw(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.withdraw(companyId, runId, request);
  }

  /** Closes an {@code APPROVED} payroll run, publishing payslips and enabling bank exports. */
  @PostMapping("/{runId}/close")
  public PayrollRunDetailResponse close(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.close(companyId, runId, request);
  }

  /** Reopens a {@code CLOSED} payroll run back to {@code DRAFT} with a mandatory reason. */
  @PostMapping("/{runId}/reopen")
  public PayrollRunDetailResponse reopen(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @Valid @RequestBody ReopenRunRequest request) {
    return service.reopen(companyId, runId, request);
  }
}
