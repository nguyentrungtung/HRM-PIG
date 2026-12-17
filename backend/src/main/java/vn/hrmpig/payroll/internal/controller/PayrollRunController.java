package vn.hrmpig.payroll.internal.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.CreatePayrollRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayrollRunSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.ReopenRunRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.RunActionRequest;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.UpdateAdjustmentRequest;
import vn.hrmpig.payroll.internal.service.MyPayslipService;
import vn.hrmpig.payroll.internal.service.PayrollExportService;
import vn.hrmpig.payroll.internal.service.PayrollExportService.ExportFile;
import vn.hrmpig.payroll.internal.service.PayrollRunService;
import vn.hrmpig.payroll.internal.service.PayslipAdjustmentService;
import vn.hrmpig.shared.PageResponse;
import vn.hrmpig.shared.excel.ImportResult;

/** REST endpoints for company payroll runs and HR payslip review (US-34, US-35, UC-20). */
@RestController
@RequestMapping("/api/v1")
public class PayrollRunController {

  private static final MediaType XLSX_MEDIA_TYPE =
      MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

  private final PayrollRunService service;
  private final PayslipAdjustmentService adjustments;
  private final PayrollExportService exports;
  private final MyPayslipService myPayslips;

  PayrollRunController(
      PayrollRunService service,
      PayslipAdjustmentService adjustments,
      PayrollExportService exports,
      MyPayslipService myPayslips) {
    this.service = service;
    this.adjustments = adjustments;
    this.exports = exports;
    this.myPayslips = myPayslips;
  }

  /** Lists monthly payroll runs of {@code companyId}. */
  @GetMapping("/companies/{companyId}/payroll-runs")
  public List<PayrollRunSummaryResponse> list(@PathVariable UUID companyId) {
    return service.list(companyId);
  }

  /** Creates a new payroll run from a closed timesheet and queues background calculation. */
  @PostMapping("/companies/{companyId}/payroll-runs")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public PayrollRunDetailResponse create(
      @PathVariable UUID companyId, @Valid @RequestBody CreatePayrollRunRequest request) {
    return service.create(companyId, request);
  }

  /** Reads full detail, calculation progress, and workflow timeline of one payroll run. */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}")
  public PayrollRunDetailResponse get(@PathVariable UUID companyId, @PathVariable UUID runId) {
    return service.get(companyId, runId);
  }

  /** Lists paginated employee payslips inside {@code runId}. */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}/payslips")
  public PageResponse<PayslipSummaryResponse> listPayslips(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestParam(required = false) String q,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    return service.listPayslips(companyId, runId, q, page, size);
  }

  /** Reads one employee's detailed payslip breakdown inside {@code runId}. */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}")
  public PayslipDetailResponse getPayslip(
      @PathVariable UUID companyId, @PathVariable UUID runId, @PathVariable UUID payslipId) {
    return service.getPayslip(companyId, runId, payslipId);
  }

  /** Downloads a Unicode Vietnamese PDF of one employee's payslip inside {@code runId} for HR. */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}/pdf")
  public ResponseEntity<byte[]> exportPayslipPdf(
      @PathVariable UUID companyId, @PathVariable UUID runId, @PathVariable UUID payslipId) {
    return MyPayslipController.pdfResponse(myPayslips.exportHrPdf(companyId, runId, payslipId));
  }

  /** Updates bonus / other deduction on one payslip and recalculates immediately (AC3). */
  @PatchMapping("/companies/{companyId}/payroll-runs/{runId}/payslips/{payslipId}")
  public PayslipDetailResponse updateAdjustment(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @PathVariable UUID payslipId,
      @Valid @RequestBody UpdateAdjustmentRequest request) {
    return adjustments.updateInline(companyId, runId, payslipId, request);
  }

  /** Downloads the Excel template for bulk bonus / other-deduction adjustments. */
  @GetMapping("/payroll-adjustment-import-template")
  public ResponseEntity<byte[]> adjustmentTemplate() {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(XLSX_MEDIA_TYPE);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename("mau-thuong-khau-tru.xlsx").build());
    return ResponseEntity.ok().headers(headers).body(adjustments.templateWorkbook());
  }

  /** Imports bonuses and other deductions from Excel all-or-nothing (US-34, AC3). */
  @PostMapping(
      path = "/companies/{companyId}/payroll-runs/{runId}/adjustments/import",
      consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ImportResult importAdjustments(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestPart("file") MultipartFile file) {
    return adjustments.importExcel(companyId, runId, file);
  }

  /** Re-runs asynchronous calculation for a {@code DRAFT} payroll run. */
  @PostMapping("/companies/{companyId}/payroll-runs/{runId}/recalculate")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public PayrollRunDetailResponse recalculate(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.recalculate(companyId, runId, request);
  }

  /** Submits a ready {@code DRAFT} payroll run through the {@code PAYROLL_RUN} workflow route. */
  @PostMapping("/companies/{companyId}/payroll-runs/{runId}/submit")
  public PayrollRunDetailResponse submit(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.submit(companyId, runId, request);
  }

  /** Withdraws a {@code PENDING_APPROVAL} payroll run back to {@code DRAFT}. */
  @PostMapping("/companies/{companyId}/payroll-runs/{runId}/withdraw")
  public PayrollRunDetailResponse withdraw(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.withdraw(companyId, runId, request);
  }

  /** Closes an {@code APPROVED} payroll run, publishing payslips and enabling bank exports. */
  @PostMapping("/companies/{companyId}/payroll-runs/{runId}/close")
  public PayrollRunDetailResponse close(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestBody(required = false) RunActionRequest request) {
    return service.close(companyId, runId, request);
  }

  /** Reopens a {@code CLOSED} payroll run back to {@code DRAFT} with a mandatory reason. */
  @PostMapping("/companies/{companyId}/payroll-runs/{runId}/reopen")
  public PayrollRunDetailResponse reopen(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @Valid @RequestBody ReopenRunRequest request) {
    return service.reopen(companyId, runId, request);
  }

  /** Exports detailed payroll summary Excel (UC-20 A2). */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}/export")
  public ResponseEntity<byte[]> exportSummary(
      @PathVariable UUID companyId, @PathVariable UUID runId) {
    return xlsxResponse(exports.exportSummary(companyId, runId));
  }

  /** Exports bank payout Excel for a {@code CLOSED} payroll run (AC5, BR-29, Q1). */
  @GetMapping("/companies/{companyId}/payroll-runs/{runId}/bank-export")
  public ResponseEntity<byte[]> exportBankTransfer(
      @PathVariable UUID companyId,
      @PathVariable UUID runId,
      @RequestParam(required = false) UUID templateId) {
    return xlsxResponse(exports.exportBankTransfer(companyId, runId, templateId));
  }

  private static ResponseEntity<byte[]> xlsxResponse(ExportFile file) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(XLSX_MEDIA_TYPE);
    headers.setContentDisposition(
        ContentDisposition.attachment().filename(file.filename()).build());
    return ResponseEntity.ok().headers(headers).body(file.bytes());
  }
}
