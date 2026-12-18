package vn.hrmpig.payroll.internal.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.ClosedMonthTimesheet;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.PayslipDetailResponse;
import vn.hrmpig.payroll.internal.dto.PayrollRunDtos.UpdateAdjustmentRequest;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.PayrollCalcStatus;
import vn.hrmpig.payroll.internal.entity.PayrollRun;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.repository.EmployeeSalaryRepository;
import vn.hrmpig.payroll.internal.repository.PayrollRunRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.ComputedPayslip;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.EmployeeCalcInput;
import vn.hrmpig.payroll.internal.service.PayrollCalculationEngine.PreparedRun;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.StaleEdits;
import vn.hrmpig.shared.excel.ExcelExports;
import vn.hrmpig.shared.excel.ExcelExports.SheetSpec;
import vn.hrmpig.shared.excel.ExcelImports;
import vn.hrmpig.shared.excel.ExcelRow;
import vn.hrmpig.shared.excel.ImportResult;
import vn.hrmpig.shared.excel.RowError;

/**
 * Handles inline and all-or-nothing Excel bonus / other-deduction adjustments inside a {@code
 * DRAFT} payroll run with immediate recalculation (US-34, AC3).
 */
@Service
public class PayslipAdjustmentService {

  private static final long MAX_AMOUNT = 100_000_000_000L;
  private static final String COL_CODE = "Mã NV";
  private static final String COL_BONUS = "Thưởng";
  private static final String COL_DEDUCTION = "Khấu trừ khác";
  private static final String COL_NOTE = "Ghi chú";
  private static final List<String> REQUIRED_COLS = List.of(COL_CODE, COL_BONUS, COL_DEDUCTION);
  private static final List<String> AUDIT_FIELDS =
      List.of("bonusAmount", "otherDeductionAmount", "adjustmentNote");

  private final PayrollRunRepository runs;
  private final PayslipRepository payslips;
  private final EmployeeSalaryRepository salaries;
  private final AttendanceFacade attendance;
  private final PayrollGuard guard;
  private final AuditFacade audit;
  private final PayrollConfigBuilder configBuilder;
  private final PayrollCalculationEngine engine;
  private final JsonMapper json;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PayslipAdjustmentService(
      PayrollRunRepository runs,
      PayslipRepository payslips,
      EmployeeSalaryRepository salaries,
      AttendanceFacade attendance,
      PayrollGuard guard,
      AuditFacade audit,
      PayrollConfigBuilder configBuilder,
      PayrollCalculationEngine engine,
      JsonMapper json) {
    this.runs = runs;
    this.payslips = payslips;
    this.salaries = salaries;
    this.attendance = attendance;
    this.guard = guard;
    this.audit = audit;
    this.configBuilder = configBuilder;
    this.engine = engine;
    this.json = json;
  }

  /** Builds the downloadable Excel template for importing bonuses and other deductions. */
  public byte[] templateWorkbook() {
    guard.caller();
    return ExcelExports.workbook(
        List.of(
            new SheetSpec(
                "ThuongKhauTru",
                List.of(COL_CODE, COL_BONUS, COL_DEDUCTION, COL_NOTE),
                List.of(List.of("NV0001", 1_000_000L, 0L, "Thưởng hoàn thành dự án")))));
  }

  /**
   * Updates bonus/other deduction on one payslip and immediately recalculates it and run totals.
   */
  @Transactional
  public PayslipDetailResponse updateInline(
      UUID companyId, UUID runId, UUID payslipId, UpdateAdjustmentRequest request) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    PayrollRun run = lockEditableRun(companyId, runId);
    Payslip slip =
        payslips
            .findByIdAndPayRunIdAndCompanyId(payslipId, runId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.PAYSLIP_NOT_FOUND, "Payslip not found"));
    if (request.version() != null) {
      StaleEdits.check(request.version(), slip.getVersion());
    }
    final long prevGross = slip.getGrossAmount();
    final long prevInsurance = slip.getInsuranceAmount();
    final long prevPit = slip.getPitAmount();
    final long prevNet = slip.getNetAmount();
    slip.applyAdjustments(
        request.bonusAmount(),
        request.otherDeductionAmount(),
        blankToNull(request.adjustmentNote()));

    PreparedRun prepared = engine.prepare(configBuilder.readSnapshot(run.getConfigSnapshotJson()));
    ClosedMonthTimesheet closed = requireClosedTimesheet(companyId, run.getMonth());
    EmployeeSalary salary =
        salaries
            .findFirstByCompanyIdAndEmployeeIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                companyId, slip.getEmployeeId(), run.getMonth().atEndOfMonth())
            .orElse(null);
    ComputedPayslip computed =
        engine.compute(
            prepared,
            new EmployeeCalcInput(
                closed.byEmployeeId().get(slip.getEmployeeId()),
                closed.standardWorkdays(),
                salary,
                slip.getBonusAmount(),
                slip.getOtherDeductionAmount()));
    slip.applyCalculation(computed.attendanceUnits(), computed.money());
    Payslip savedSlip = payslips.saveAndFlush(slip);

    run.adjustTotals(
        savedSlip.getGrossAmount() - prevGross,
        savedSlip.getInsuranceAmount() - prevInsurance,
        savedSlip.getPitAmount() - prevPit,
        savedSlip.getNetAmount() - prevNet);
    runs.saveAndFlush(run);
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.UPDATE,
            PayrollRunService.ENTITY_PAYSLIP,
            savedSlip.getId(),
            AUDIT_FIELDS));
    return PayrollRunMapper.toPayslipDetail(run, savedSlip, json);
  }

  /**
   * Imports bonus/other-deduction rows all-or-nothing from Excel and recalculates affected payslips
   * (permission checked before parsing file — LESSONS 2026-12-17).
   */
  @Transactional
  public ImportResult importExcel(UUID companyId, UUID runId, MultipartFile file) {
    final CallerAccess caller = guard.requireCompanySensitive(companyId, Action.UPDATE);
    PayrollRun run = lockEditableRun(companyId, runId);
    List<ExcelRow> rows = ExcelImports.read(file, REQUIRED_COLS);
    List<Payslip> allSlips = payslips.findByPayRunIdOrderByEmployeeCodeAsc(runId);
    Map<String, Payslip> byCode = new LinkedHashMap<>();
    for (Payslip p : allSlips) {
      byCode.put(p.getEmployeeCode().toLowerCase(Locale.ROOT), p);
    }

    List<ParsedAdjustment> parsed = parseAndValidate(rows, byCode);
    recalculateImported(companyId, run, parsed);
    run.updateTotals(PayrollConfigBuilder.sumTotals(allSlips));
    runs.saveAndFlush(run);
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.UPDATE,
            PayrollRunService.ENTITY_RUN,
            runId,
            AUDIT_FIELDS));
    return new ImportResult(parsed.size());
  }

  private void recalculateImported(
      UUID companyId, PayrollRun run, List<ParsedAdjustment> adjustments) {
    PreparedRun prepared = engine.prepare(configBuilder.readSnapshot(run.getConfigSnapshotJson()));
    ClosedMonthTimesheet closed = requireClosedTimesheet(companyId, run.getMonth());
    List<UUID> empIds = adjustments.stream().map(a -> a.slip().getEmployeeId()).toList();
    Map<UUID, EmployeeSalary> salaryMap =
        effectiveSalaries(companyId, empIds, run.getMonth().atEndOfMonth());
    List<Payslip> updated = new ArrayList<>(adjustments.size());
    for (ParsedAdjustment adj : adjustments) {
      Payslip slip = adj.slip();
      slip.applyAdjustments(adj.bonus(), adj.deduction(), adj.note());
      ComputedPayslip computed =
          engine.compute(
              prepared,
              new EmployeeCalcInput(
                  closed.byEmployeeId().get(slip.getEmployeeId()),
                  closed.standardWorkdays(),
                  salaryMap.get(slip.getEmployeeId()),
                  slip.getBonusAmount(),
                  slip.getOtherDeductionAmount()));
      slip.applyCalculation(computed.attendanceUnits(), computed.money());
      updated.add(slip);
    }
    payslips.saveAllAndFlush(updated);
  }

  private static List<ParsedAdjustment> parseAndValidate(
      List<ExcelRow> rows, Map<String, Payslip> byCode) {
    List<RowError> errors = new ArrayList<>();
    List<ParsedAdjustment> parsed = new ArrayList<>(rows.size());
    Set<String> seenCodes = new HashSet<>();
    for (ExcelRow row : rows) {
      validateRow(row, byCode, seenCodes, errors, parsed);
    }
    if (!errors.isEmpty()) {
      throw ExcelImports.rowsInvalid(rows.size(), errors);
    }
    return parsed;
  }

  private static void validateRow(
      ExcelRow row,
      Map<String, Payslip> byCode,
      Set<String> seenCodes,
      List<RowError> errors,
      List<ParsedAdjustment> parsed) {
    Payslip slip = resolveSlip(row, byCode, seenCodes, errors);
    if (slip == null) {
      return;
    }
    int before = errors.size();
    Long bonus = readVnd(row, COL_BONUS, "Số tiền thưởng phải là số nguyên >= 0", errors);
    Long deduction = readVnd(row, COL_DEDUCTION, "Khấu trừ khác phải là số nguyên >= 0", errors);
    String note = readNote(row, errors);
    if (errors.size() == before) {
      parsed.add(new ParsedAdjustment(slip, bonus, deduction, note));
    }
  }

  private static Payslip resolveSlip(
      ExcelRow row, Map<String, Payslip> byCode, Set<String> seenCodes, List<RowError> errors) {
    String rawCode = row.get(COL_CODE);
    String key = rawCode == null ? "" : rawCode.strip().toLowerCase(Locale.ROOT);
    Payslip slip = byCode.get(key);
    if (key.isEmpty() || slip == null) {
      errors.add(new RowError(row.number(), COL_CODE, "Mã nhân viên không có trong kỳ lương"));
      return null;
    }
    if (!seenCodes.add(key)) {
      errors.add(new RowError(row.number(), COL_CODE, "Trùng mã nhân viên trong tệp"));
      return null;
    }
    return slip;
  }

  private static Long readVnd(ExcelRow row, String col, String errorMsg, List<RowError> errors) {
    Long value = parseOptionalVnd(row.get(col));
    if (value == null) {
      errors.add(new RowError(row.number(), col, errorMsg));
    }
    return value;
  }

  private static String readNote(ExcelRow row, List<RowError> errors) {
    String note = blankToNull(row.get(COL_NOTE));
    if (note != null && note.length() > 500) {
      errors.add(new RowError(row.number(), COL_NOTE, "Ghi chú tối đa 500 ký tự"));
    }
    return note;
  }

  private static Long parseOptionalVnd(String raw) {
    if (raw == null || raw.isBlank()) {
      return 0L;
    }
    return ExcelImports.wholeLong(raw, MAX_AMOUNT);
  }

  private Map<UUID, EmployeeSalary> effectiveSalaries(
      UUID companyId, List<UUID> empIds, LocalDate asOf) {
    Map<UUID, EmployeeSalary> effective = new LinkedHashMap<>();
    salaries.findByCompanyIdAndEmployeeIdIn(companyId, empIds).stream()
        .filter(s -> !s.getEffectiveFrom().isAfter(asOf))
        .sorted(Comparator.comparing(EmployeeSalary::getEffectiveFrom).reversed())
        .forEach(s -> effective.putIfAbsent(s.getEmployeeId(), s));
    return effective;
  }

  private ClosedMonthTimesheet requireClosedTimesheet(UUID companyId, YearMonth month) {
    return attendance
        .closedMonthSummaries(companyId, month)
        .orElseThrow(() ->
            new BusinessException(
                PayrollErrorCode.TIMESHEET_NOT_CLOSED,
                "Timesheet must remain closed to recalculate payroll adjustments for " + month,
                Map.of("month", month.toString())));
  }

  private PayrollRun lockEditableRun(UUID companyId, UUID runId) {
    PayrollRun run =
        runs.lockByIdAndCompanyId(runId, companyId)
            .orElseThrow(() ->
                new BusinessException(PayrollErrorCode.RUN_NOT_FOUND, "Payroll run not found"));
    if (run.getStatus() != PayrollRunStatus.DRAFT) {
      throw new BusinessException(
          PayrollErrorCode.RUN_INVALID_STATE, "Only DRAFT payroll runs can be edited");
    }
    if (run.getCalcStatus() != PayrollCalcStatus.READY) {
      throw new BusinessException(
          PayrollErrorCode.RUN_NOT_READY, "Payroll run calculation is not ready");
    }
    return run;
  }

  private static String blankToNull(String s) {
    return s == null || s.isBlank() ? null : s.strip();
  }

  private record ParsedAdjustment(Payslip slip, long bonus, long deduction, String note) {}
}
