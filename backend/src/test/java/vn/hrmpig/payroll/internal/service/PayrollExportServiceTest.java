package vn.hrmpig.payroll.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.payroll.internal.entity.BankExportField;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunConfigRef;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunTotals;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.entity.Payslip.AttendanceUnits;
import vn.hrmpig.payroll.internal.entity.Payslip.EmployeeRef;
import vn.hrmpig.payroll.internal.entity.Payslip.MonetarySnapshot;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.BankExportTemplateService.ResolvedColumn;
import vn.hrmpig.payroll.internal.service.BankExportTemplateService.ResolvedTemplate;
import vn.hrmpig.payroll.internal.service.PayrollExportService.ExportFile;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for {@link PayrollExportService}: CLOSED gate, leading-zero STK, SEC-14, audit. */
class PayrollExportServiceTest {

  private final UUID groupId = UUID.randomUUID();
  private final UUID companyId = UUID.randomUUID();
  private final UUID runId = UUID.randomUUID();

  private PayrollRunRepository runs;
  private PayslipRepository payslips;
  private BankExportTemplateService templates;
  private PayrollGuard guard;
  private AuditFacade audit;
  private PayrollExportService service;

  @BeforeEach
  void setUp() {
    runs = mock(PayrollRunRepository.class);
    payslips = mock(PayslipRepository.class);
    templates = mock(BankExportTemplateService.class);
    guard = mock(PayrollGuard.class);
    audit = mock(AuditFacade.class);
    service = new PayrollExportService(runs, payslips, templates, guard, audit);
    CallerAccess caller = mock(CallerAccess.class);
    when(caller.accountId()).thenReturn(UUID.randomUUID());
    when(caller.email()).thenReturn("hr@test.vn");
    when(guard.requireCompanySensitive(companyId, Action.VIEW)).thenReturn(caller);
  }

  @Test
  void rejectsBankExportWhenRunIsNotClosed() {
    PayrollRun draft = newRun();
    when(runs.findByIdAndCompanyId(runId, companyId)).thenReturn(Optional.of(draft));

    assertThatThrownBy(() -> service.exportBankTransfer(companyId, runId, null))
        .isInstanceOf(BusinessException.class)
        .extracting(e -> ((BusinessException) e).getErrorCode())
        .isEqualTo(PayrollErrorCode.RUN_NOT_CLOSED);
  }

  @Test
  void exportsBankTransferPreservingLeadingZerosAndNeutralizingFormulas() throws Exception {
    PayrollRun closed = closedRun();
    when(runs.findByIdAndCompanyId(runId, companyId)).thenReturn(Optional.of(closed));
    when(templates.resolveForExport(companyId, null))
        .thenReturn(
            new ResolvedTemplate(
                "VCB",
                "Luong {month} - {employee_code}",
                List.of(
                    new ResolvedColumn(BankExportField.STT, "STT"),
                    new ResolvedColumn(BankExportField.FULL_NAME, "Họ tên"),
                    new ResolvedColumn(BankExportField.BANK_ACCOUNT, "Số TK"),
                    new ResolvedColumn(BankExportField.NET_AMOUNT, "Thực lĩnh"),
                    new ResolvedColumn(BankExportField.TRANSFER_NOTE, "Nội dung CK"))));
    Payslip slip = samplePayslip("=CMD()", "0011002233445", 18_543_210L);
    when(payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId)).thenReturn(List.of(slip));

    ExportFile file = service.exportBankTransfer(companyId, runId, null);
    assertThat(file.filename()).isEqualTo("chi-luong-2027-03.xlsx");

    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Số TK");
      assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("'=CMD()");
      Cell stk = sheet.getRow(1).getCell(2);
      assertThat(stk.getCellType()).isEqualTo(CellType.STRING);
      assertThat(stk.getStringCellValue()).isEqualTo("0011002233445");
      assertThat((long) sheet.getRow(1).getCell(3).getNumericCellValue()).isEqualTo(18_543_210L);
      assertThat(sheet.getRow(1).getCell(4).getStringCellValue())
          .isEqualTo("Luong 03/2027 - NV001");
    }

    ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
    verify(audit).record(captor.capture());
    assertThat(captor.getValue().action()).isEqualTo(AuditAction.EXPORT);
    assertThat(captor.getValue().fields()).containsExactly("bankExport");
  }

  @Test
  void exportsDetailedSummaryWorkbookAndLogsAudit() throws Exception {
    PayrollRun run = closedRun();
    when(runs.findByIdAndCompanyId(runId, companyId)).thenReturn(Optional.of(run));
    when(payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId))
        .thenReturn(List.of(samplePayslip("Nguyễn Văn An", "0011002233445", 18_543_210L)));

    ExportFile file = service.exportSummary(companyId, runId);
    assertThat(file.filename()).isEqualTo("bang-luong-2027-03.xlsx");
    try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(file.bytes()))) {
      Sheet sheet = wb.getSheetAt(0);
      assertThat(sheet.getRow(0).getCell(13).getStringCellValue()).isEqualTo("Thực lĩnh");
      assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("Nguyễn Văn An");
      assertThat(sheet.getRow(2).getCell(2).getStringCellValue()).isEqualTo("Tổng cộng");
    }
    verify(audit).record(any(AuditEntry.class));
  }

  private PayrollRun newRun() {
    return new PayrollRun(
        groupId,
        companyId,
        YearMonth.of(2027, 3),
        new RunConfigRef(UUID.randomUUID(), 1, UUID.randomUUID(), 1, null, null, null, "{}"));
  }

  private PayrollRun closedRun() {
    PayrollRun run = newRun();
    run.finishCalculation(1, new RunTotals(20_000_000L, 1_000_000L, 456_790L, 18_543_210L));
    run.markSubmitted(UUID.randomUUID(), UUID.randomUUID(), "HR", java.time.Instant.now());
    run.markApproved(java.time.Instant.now());
    run.markClosed(UUID.randomUUID(), "HR", java.time.Instant.now());
    return run;
  }

  private Payslip samplePayslip(String name, String bankAccount, long net) {
    Payslip slip =
        new Payslip(
            groupId,
            companyId,
            runId,
            new EmployeeRef(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                "NV001",
                name,
                "Phòng KT",
                false,
                bankAccount,
                "Vietcombank",
                "SGD"));
    slip.applyCalculation(
        new AttendanceUnits(new BigDecimal("22"), new BigDecimal("22"), new BigDecimal("22")),
        new MonetarySnapshot(20_000_000L, 1_000_000L, 8_000_000L, 456_790L, net, "{}"));
    return slip;
  }
}
