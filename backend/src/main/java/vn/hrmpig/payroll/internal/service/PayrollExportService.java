package vn.hrmpig.payroll.internal.service;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.payroll.internal.entity.BankExportField;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.BankExportTemplateService.ResolvedColumn;
import vn.hrmpig.payroll.internal.service.BankExportTemplateService.ResolvedTemplate;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.excel.ExcelExports;
import vn.hrmpig.shared.excel.ExcelExports.SheetSpec;

/**
 * Generates Excel exports for payroll runs: flexible bank payout workbooks (only when {@code
 * CLOSED}, AC5, BR-29) and detailed payroll summary sheets (UC-20 A2). All string cells flow
 * through {@link ExcelExports#safeCellValue} (SEC-14) and bank account numbers remain strings so
 * leading zeros are preserved.
 */
@Service
public class PayrollExportService {

  private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MM/yyyy");
  private static final List<String> SUMMARY_HEADERS =
      List.of(
          "STT",
          "Mã NV",
          "Họ tên",
          "Đơn vị",
          "Công chuẩn",
          "Công thực tế",
          "Công hưởng lương",
          "Thưởng",
          "Khấu trừ khác",
          "Tổng thu nhập",
          "Bảo hiểm (NLĐ)",
          "Thu nhập tính thuế",
          "Thuế TNCN",
          "Thực lĩnh",
          "Ngân hàng",
          "Ghi chú");

  private static final Map<BankExportField, FieldExtractor> EXTRACTORS = buildExtractors();

  private final PayrollRunRepository runs;
  private final PayslipRepository payslips;
  private final BankExportTemplateService templates;
  private final PayrollGuard guard;
  private final AuditFacade audit;

  PayrollExportService(
      PayrollRunRepository runs,
      PayslipRepository payslips,
      BankExportTemplateService templates,
      PayrollGuard guard,
      AuditFacade audit) {
    this.runs = runs;
    this.payslips = payslips;
    this.templates = templates;
    this.guard = guard;
    this.audit = audit;
  }

  /** Exports bank payout Excel for a {@code CLOSED} payroll run using a configurable template. */
  @Transactional
  public ExportFile exportBankTransfer(UUID companyId, UUID runId, UUID templateId) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.VIEW);
    PayrollRun run = findRun(companyId, runId);
    if (run.getStatus() != PayrollRunStatus.CLOSED) {
      throw new BusinessException(
          PayrollErrorCode.RUN_NOT_CLOSED,
          "Payroll run must be closed before exporting bank payout file");
    }
    ResolvedTemplate template = templates.resolveForExport(companyId, templateId);
    List<Payslip> list = payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId);
    YearMonth month = run.getMonth();
    List<String> headers = template.columns().stream().map(ResolvedColumn::header).toList();
    List<List<Object>> rows = new ArrayList<>(list.size());
    for (int i = 0; i < list.size(); i++) {
      RowContext ctx = new RowContext(list.get(i), i + 1, month, template.transferNotePattern());
      rows.add(
          template.columns().stream().map(c -> EXTRACTORS.get(c.field()).extract(ctx)).toList());
    }
    byte[] bytes = ExcelExports.workbook(List.of(new SheetSpec("Chi luong", headers, rows)));
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.EXPORT,
            PayrollRunService.ENTITY_RUN,
            runId,
            List.of("bankExport")));
    return new ExportFile("chi-luong-" + month + ".xlsx", bytes);
  }

  /** Exports detailed payroll summary Excel for HR review or archival (UC-20 A2). */
  @Transactional
  public ExportFile exportSummary(UUID companyId, UUID runId) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.VIEW);
    PayrollRun run = findRun(companyId, runId);
    List<Payslip> list = payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId);
    List<List<Object>> rows = new ArrayList<>(list.size() + 1);
    for (int i = 0; i < list.size(); i++) {
      rows.add(summaryRow(i + 1, list.get(i)));
    }
    rows.add(totalsRow(run));
    byte[] bytes =
        ExcelExports.workbook(List.of(new SheetSpec("Bang luong", SUMMARY_HEADERS, rows)));
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.EXPORT,
            PayrollRunService.ENTITY_RUN,
            runId,
            List.of("summaryExport")));
    return new ExportFile("bang-luong-" + run.getMonth() + ".xlsx", bytes);
  }

  private PayrollRun findRun(UUID companyId, UUID runId) {
    return runs.findByIdAndCompanyId(runId, companyId)
        .orElseThrow(
            () -> new BusinessException(PayrollErrorCode.RUN_NOT_FOUND, "Payroll run not found"));
  }

  private static List<Object> summaryRow(int index, Payslip p) {
    return List.of(
        index,
        nonNull(p.getEmployeeCode()),
        nonNull(p.getEmployeeName()),
        nonNull(p.getUnitName()),
        p.getStandardUnits(),
        p.getWorkUnits(),
        p.getPaidUnits(),
        p.getBonusAmount(),
        p.getOtherDeductionAmount(),
        p.getGrossAmount(),
        p.getInsuranceAmount(),
        p.getTaxableIncomeAmount(),
        p.getPitAmount(),
        p.getNetAmount(),
        nonNull(p.getBankName()),
        nonNull(p.getAdjustmentNote()));
  }

  private static List<Object> totalsRow(PayrollRun run) {
    return List.of(
        "",
        "",
        "Tổng cộng",
        "",
        "",
        "",
        "",
        "",
        "",
        run.getTotalGross(),
        run.getTotalInsurance(),
        "",
        run.getTotalPit(),
        run.getTotalNet(),
        "",
        "");
  }

  private static Map<BankExportField, FieldExtractor> buildExtractors() {
    Map<BankExportField, FieldExtractor> map = new EnumMap<>(BankExportField.class);
    map.put(BankExportField.STT, RowContext::index);
    map.put(BankExportField.EMPLOYEE_CODE, c -> nonNull(c.slip().getEmployeeCode()));
    map.put(BankExportField.FULL_NAME, c -> nonNull(c.slip().getEmployeeName()));
    map.put(BankExportField.BANK_ACCOUNT, c -> nonNull(c.slip().getBankAccount()));
    map.put(BankExportField.BANK_NAME, c -> nonNull(c.slip().getBankName()));
    map.put(BankExportField.BANK_BRANCH, c -> nonNull(c.slip().getBankBranch()));
    map.put(BankExportField.NET_AMOUNT, c -> c.slip().getNetAmount());
    map.put(BankExportField.TRANSFER_NOTE, PayrollExportService::renderNote);
    map.put(BankExportField.UNIT_NAME, c -> nonNull(c.slip().getUnitName()));
    map.put(BankExportField.MONTH, c -> c.month().format(MONTH_LABEL));
    return Map.copyOf(map);
  }

  private static String renderNote(RowContext ctx) {
    String base =
        ctx.notePattern() == null || ctx.notePattern().isBlank()
            ? vn.hrmpig.payroll.internal.dto.BankExportTemplateDtos.DEFAULT_NOTE_PATTERN
            : ctx.notePattern();
    Payslip p = ctx.slip();
    return base.replace("{month}", ctx.month().format(MONTH_LABEL))
        .replace("{month_iso}", ctx.month().toString())
        .replace("{employee_code}", nonNull(p.getEmployeeCode()))
        .replace("{full_name}", nonNull(p.getEmployeeName()))
        .replace("{unit_name}", nonNull(p.getUnitName()));
  }

  private static String nonNull(String value) {
    return value == null ? "" : value;
  }

  @FunctionalInterface
  private interface FieldExtractor {
    Object extract(RowContext ctx);
  }

  private record RowContext(Payslip slip, int index, YearMonth month, String notePattern) {}

  /** Generated binary export payload and suggested download filename. */
  public record ExportFile(String filename, byte[] bytes) {}
}
