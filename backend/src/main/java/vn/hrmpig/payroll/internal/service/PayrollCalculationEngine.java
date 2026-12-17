package vn.hrmpig.payroll.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.payroll.OvertimeRatesDto;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemKind;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PayrollConfigSnapshot;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload;
import vn.hrmpig.payroll.internal.dto.PayslipDetailPayload.PayslipLineDto;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.Payslip.AttendanceUnits;
import vn.hrmpig.payroll.internal.entity.Payslip.MonetarySnapshot;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator.EvaluationResult;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator.ItemResult;
import vn.hrmpig.payroll.internal.service.formula.FormulaItemSpec;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedFormulaSet;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedItem;
import vn.hrmpig.payroll.internal.service.formula.SystemVariables;
import vn.hrmpig.payroll.internal.service.tax.TaxCalculator;
import vn.hrmpig.shared.BusinessException;

/**
 * Pure deterministic payroll calculation engine evaluating one employee's payslip against a
 * prepared {@link PayrollConfigSnapshot} (BR-26, BR-27, BR-28, NFR-08).
 */
@Component
public class PayrollCalculationEngine {

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final Set<String> SUMMARY_CODES =
      Set.of("tong_thu_nhap", "giam_tru_gia_canh", "thu_nhap_tinh_thue", "thuc_linh");

  /** Pre-validated formula set, config variables, and PIT function shared across a whole run. */
  public record PreparedRun(
      ValidatedFormulaSet validated,
      Map<String, BigDecimal> configVars,
      UnaryOperator<BigDecimal> pitCalc) {}

  /** Per-employee inputs for one calculation pass. */
  public record EmployeeCalcInput(
      EmployeeTimesheetSummary attendance,
      int fallbackStandardWorkdays,
      EmployeeSalary salary,
      long bonusAmount,
      long otherDeductionAmount) {}

  /** Computed attendance, monetary totals, and structured breakdown for one payslip. */
  public record ComputedPayslip(
      AttendanceUnits attendanceUnits, MonetarySnapshot money, PayslipDetailPayload detail) {}

  private final FormulaSetValidator validator;
  private final FormulaEvaluator evaluator;
  private final TaxCalculator taxCalculator;
  private final JsonMapper json;

  PayrollCalculationEngine(
      FormulaSetValidator validator,
      FormulaEvaluator evaluator,
      TaxCalculator taxCalculator,
      JsonMapper json) {
    this.validator = validator;
    this.evaluator = evaluator;
    this.taxCalculator = taxCalculator;
    this.json = json;
  }

  /** Validates formula items once and prepares shared statutory config variables for a run. */
  public PreparedRun prepare(PayrollConfigSnapshot snapshot) {
    List<FormulaItemSpec> specs =
        snapshot.items().stream()
            .map(i ->
                new FormulaItemSpec(i.code(), i.name(), i.kind(), i.displayOrder(), i.expression()))
            .toList();
    ValidatedFormulaSet validated = validator.validate(specs);
    requireConfigTables(validated, snapshot);
    Map<String, BigDecimal> configVars = buildConfigVars(snapshot);
    UnaryOperator<BigDecimal> pitCalc = buildPitCalc(snapshot);
    return new PreparedRun(validated, Map.copyOf(configVars), pitCalc);
  }

  /** Evaluates one employee's payslip deterministically to single-VND precision (NFR-08). */
  public ComputedPayslip compute(PreparedRun prepared, EmployeeCalcInput input) {
    Map<String, BigDecimal> env = buildEnv(prepared.configVars(), input);
    EvaluationResult eval = evaluator.evaluate(prepared.validated(), env, prepared.pitCalc());
    List<PayslipLineDto> lines = new ArrayList<>(prepared.validated().items().size());
    Map<String, Long> amounts = new LinkedHashMap<>();
    for (ValidatedItem item : prepared.validated().items()) {
      ItemResult res = eval.byCode().get(item.code());
      long vnd = toVnd(res.amount());
      lines.add(
          new PayslipLineDto(item.code(), item.name(), item.kind(), item.displayOrder(), vnd));
      amounts.put(item.code(), vnd);
    }
    PayslipDetailPayload detail = new PayslipDetailPayload(env, lines);
    MonetarySnapshot money =
        summarize(lines, amounts, input.otherDeductionAmount(), json.writeValueAsString(detail));
    return new ComputedPayslip(extractAttendanceUnits(input), money, detail);
  }

  private void requireConfigTables(ValidatedFormulaSet validated, PayrollConfigSnapshot snapshot) {
    for (String ref : FormulaSetValidator.referencedVariables(validated)) {
      if (SystemVariables.INSURANCE_CONFIG_CODES.contains(ref) && snapshot.insurance() == null) {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective INSURANCE table for payroll month",
            Map.of("tableType", "INSURANCE"));
      }
      if (SystemVariables.DEDUCTION_CONFIG_CODES.contains(ref)
          && snapshot.familyDeduction() == null) {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective FAMILY_DEDUCTION table for payroll month",
            Map.of("tableType", "FAMILY_DEDUCTION"));
      }
    }
  }

  private UnaryOperator<BigDecimal> buildPitCalc(PayrollConfigSnapshot snapshot) {
    if (snapshot.pit() == null) {
      return x -> {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective PIT_BRACKET table for payroll month",
            Map.of("tableType", "PIT_BRACKET"));
      };
    }
    return taxable -> taxCalculator.progressivePit(taxable, snapshot.pit().brackets());
  }

  private static Map<String, BigDecimal> buildConfigVars(PayrollConfigSnapshot snapshot) {
    Map<String, BigDecimal> env = new LinkedHashMap<>();
    OvertimeRatesDto ot = snapshot.overtimeRates();
    if (ot != null) {
      env.put("he_so_ot_ngay_thuong", ratio(ot.weekdayRate()));
      env.put("he_so_ot_ngay_nghi", ratio(ot.weeklyOffRate()));
      env.put("he_so_ot_ngay_le", ratio(ot.holidayRate()));
    }
    InsurancePayload ins = snapshot.insurance();
    if (ins != null) {
      for (InsuranceItemPayload item : ins.items()) {
        putInsuranceVar(env, item);
      }
    }
    FamilyDeductionPayload ded = snapshot.familyDeduction();
    if (ded != null) {
      env.put("giam_tru_ban_than", ded.selfDeduction());
      env.put("giam_tru_phu_thuoc", ded.dependentDeduction());
    }
    return env;
  }

  private static void putInsuranceVar(Map<String, BigDecimal> env, InsuranceItemPayload item) {
    BigDecimal rate = item.employeeRatePct().divide(HUNDRED, 4, RoundingMode.HALF_UP);
    switch (item.code()) {
      case "BHXH" -> {
        env.put("ty_le_bhxh_nld", rate);
        env.put("tran_bhxh_bhyt", item.capAmount());
      }
      case "BHYT" -> {
        env.put("ty_le_bhyt_nld", rate);
        env.put("tran_bhyt", item.capAmount());
      }
      case "BHTN" -> {
        env.put("ty_le_bhtn_nld", rate);
        env.put("tran_bhtn", item.capAmount());
      }
      default -> {
        // validated on save
      }
    }
  }

  private static Map<String, BigDecimal> buildEnv(
      Map<String, BigDecimal> configVars, EmployeeCalcInput input) {
    Map<String, BigDecimal> env = new LinkedHashMap<>();
    for (SystemVariables.VariableDef def : SystemVariables.ALL) {
      env.put(def.code(), BigDecimal.ZERO);
    }
    env.putAll(configVars);
    applyAttendance(env, input.attendance(), input.fallbackStandardWorkdays());
    applySalary(env, input.salary());
    env.put("thuong", BigDecimal.valueOf(input.bonusAmount()));
    env.put("khau_tru_khac", BigDecimal.valueOf(input.otherDeductionAmount()));
    return env;
  }

  private static void applyAttendance(
      Map<String, BigDecimal> env, EmployeeTimesheetSummary att, int fallbackStd) {
    if (att == null) {
      env.put("cong_chuan", BigDecimal.valueOf(fallbackStd));
      return;
    }
    env.put("cong_chuan", att.standardUnits());
    env.put("cong_thuc_te", att.workUnits());
    env.put("cong_huong_luong", att.paidUnits());
    env.put("cong_phep", att.annualLeaveUnits());
    env.put("cong_le", att.holidayUnits());
    env.put("cong_khong_luong", att.unpaidUnits());
    env.put("so_phut_di_muon", BigDecimal.valueOf(att.lateMinutes()));
    env.put("so_phut_ve_som", BigDecimal.valueOf(att.earlyMinutes()));
    env.put("gio_lam_them_ngay_thuong", att.overtimeWeekdayHours());
    env.put("gio_lam_them_ngay_nghi", att.overtimeWeeklyOffHours());
    env.put("gio_lam_them_ngay_le", att.overtimeHolidayHours());
  }

  private static void applySalary(Map<String, BigDecimal> env, EmployeeSalary salary) {
    if (salary == null) {
      return;
    }
    env.put("luong_co_ban", BigDecimal.valueOf(salary.getBaseSalary()));
    env.put("luong_dong_bh", BigDecimal.valueOf(salary.getInsuranceSalary()));
    env.put("phu_cap", BigDecimal.valueOf(salary.getTaxableAllowance()));
    env.put("phu_cap_khong_chiu_thue", BigDecimal.valueOf(salary.getNonTaxableAllowance()));
    env.put("so_nguoi_phu_thuoc", BigDecimal.valueOf(salary.getDependentsCount()));
  }

  private static AttendanceUnits extractAttendanceUnits(EmployeeCalcInput input) {
    EmployeeTimesheetSummary att = input.attendance();
    if (att == null) {
      return new AttendanceUnits(
          BigDecimal.valueOf(input.fallbackStandardWorkdays()), BigDecimal.ZERO, BigDecimal.ZERO);
    }
    return new AttendanceUnits(att.standardUnits(), att.workUnits(), att.paidUnits());
  }

  private static MonetarySnapshot summarize(
      List<PayslipLineDto> lines,
      Map<String, Long> byCode,
      long otherDeduction,
      String detailJson) {
    long gross =
        byCode.containsKey("tong_thu_nhap")
            ? byCode.get("tong_thu_nhap")
            : sumIncomeFallback(lines);
    long insurance =
        byCode.getOrDefault("bhxh_nld", 0L)
            + byCode.getOrDefault("bhyt_nld", 0L)
            + byCode.getOrDefault("bhtn_nld", 0L);
    long taxable = byCode.getOrDefault("thu_nhap_tinh_thue", 0L);
    long pit = byCode.getOrDefault("thue_tncn", 0L);
    long net =
        byCode.containsKey("thuc_linh")
            ? byCode.get("thuc_linh")
            : gross - sumDeductionFallback(lines) - otherDeduction;
    return new MonetarySnapshot(gross, insurance, taxable, pit, net, detailJson);
  }

  private static long sumIncomeFallback(List<PayslipLineDto> lines) {
    long total = 0L;
    for (PayslipLineDto line : lines) {
      if (line.kind() != FormulaItemKind.DEDUCTION && !SUMMARY_CODES.contains(line.code())) {
        total += line.amount();
      }
    }
    return total;
  }

  private static long sumDeductionFallback(List<PayslipLineDto> lines) {
    long total = 0L;
    for (PayslipLineDto line : lines) {
      if (line.kind() == FormulaItemKind.DEDUCTION) {
        total += line.amount();
      }
    }
    return total;
  }

  private static long toVnd(BigDecimal amount) {
    return amount.setScale(0, RoundingMode.HALF_UP).longValueExact();
  }

  private static BigDecimal ratio(int percent) {
    return BigDecimal.valueOf(percent).divide(HUNDRED, 4, RoundingMode.HALF_UP);
  }
}
