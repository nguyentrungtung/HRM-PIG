package vn.hrmpig.payroll.internal.controller;

import java.util.List;
import java.util.UUID;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.MyPayslipSummaryResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.service.MyPayslipService;
import vn.hrmpig.payroll.internal.service.PayrollExportService.ExportFile;

/** Employee self-service payslip endpoints (US-36, UC-21, AC8, AC9, BR-30). */
@RestController
@RequestMapping("/api/v1/my-payslips")
public class MyPayslipController {

  private final MyPayslipService service;

  MyPayslipController(MyPayslipService service) {
    this.service = service;
  }

  /** Lists the logged-in employee's published ({@code CLOSED}) payslips newest first. */
  @GetMapping
  public List<MyPayslipSummaryResponse> list() {
    return service.listMine();
  }

  /** Reads full itemized detail of one own published payslip. */
  @GetMapping("/{payslipId}")
  public PayslipDetailResponse get(@PathVariable UUID payslipId) {
    return service.getMine(payslipId);
  }

  /** Downloads a Unicode Vietnamese PDF of one own published payslip. */
  @GetMapping("/{payslipId}/pdf")
  public ResponseEntity<byte[]> pdf(@PathVariable UUID payslipId) {
    return pdfResponse(service.exportMyPdf(payslipId));
  }

  static ResponseEntity<byte[]> pdfResponse(ExportFile file) {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(MediaType.APPLICATION_PDF);
    String safeName = file.filename().replaceAll("[^A-Za-z0-9._-]", "_");
    headers.setContentDisposition(ContentDisposition.attachment().filename(safeName).build());
    return ResponseEntity.ok().headers(headers).body(file.bytes());
  }
}
