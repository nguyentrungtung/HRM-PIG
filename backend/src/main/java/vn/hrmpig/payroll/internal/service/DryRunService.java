package vn.hrmpig.payroll.internal.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.attendance.AttendanceFacade;
import vn.hrmpig.attendance.EmployeeTimesheetSummary;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeSummary;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.payroll.OvertimeRatesDto;
import vn.hrmpig.payroll.internal.dto.DryRunRequest;
import vn.hrmpig.payroll.internal.dto.DryRunResponse;
import vn.hrmpig.payroll.internal.dto.DryRunResponse.ItemValueDto;
import vn.hrmpig.payroll.internal.dto.DryRunResponse.VariableValueDto;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemResponse;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.entity.EmployeeSalary;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.service.TaxTableService.EffectiveTables;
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
import vn.hrmpig.shared.CommonErrorCode;

/**
 * Read-only formula dry-run evaluator for one employee and month (US-31, AC4, AC5). Never writes
 * payroll runs or payslips.
 */
@Service
public class DryRunService {

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final List<String> SALARY_DRY_RUN_FIELDS =
      List.of(
          "baseSalary",
          "insuranceSalary",
          "taxableAllowance",
          "nonTaxableAllowance",
          "dependentsCount");
  private static final TypeReference<List<FormulaItemResponse>> ITEMS_TYPE =
      new TypeReference<>() {};

  private final PayrollGuard guard;
  private final EmployeeFacade employees;
  private final AttendanceFacade attendance;
  private final FormulaSetRepository formulaSets;
  private final TaxTableService taxTables;
  private final OvertimeRateService overtimeRates;
  private final EmployeeSalaryService employeeSalaries;
  private final AuditFacade audit;
  private final FormulaSetValidator validator;
  private final FormulaEvaluator evaluator;
  private final TaxCalculator taxCalculator = new TaxCalculator();
  private final JsonMapper json;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  DryRunService(
      PayrollGuard guard,
      EmployeeFacade employees,
      AttendanceFacade attendance,
      FormulaSetRepository formulaSets,
      TaxTableService taxTables,
      OvertimeRateService overtimeRates,
      EmployeeSalaryService employeeSalaries,
      AuditFacade audit,
      FormulaSetValidator validator,
      FormulaEvaluator evaluator,
      JsonMapper json) {
    this.guard = guard;
    this.employees = employees;
    this.attendance = attendance;
    this.formulaSets = formulaSets;
    this.taxTables = taxTables;
    this.overtimeRates = overtimeRates;
    this.employeeSalaries = employeeSalaries;
    this.audit = audit;
    this.validator = validator;
    this.evaluator = evaluator;
    this.json = json;
  }

  /** Evaluates either inline draft items or a saved formula set without persisting anything. */
  @Transactional
  public DryRunResponse dryRun(UUID companyId, DryRunRequest request) {
    CallerAccess caller = guard.require(companyId, Action.VIEW);
    EmployeeSummary employee = loadScopedEmployee(caller, companyId, request.employeeId());
    YearMonth month = YearMonth.parse(request.month());
    ValidatedFormulaSet validated = resolveFormulaSet(companyId, request);

    ResolvedInputs resolved =
        resolveInputs(caller, companyId, employee.id(), month, request.variableOverrides());

    requireEffectiveConfigTables(validated, resolved, month);
    UnaryOperator<BigDecimal> pitCalc = buildPitCalculator(resolved.tables(), month);
    EvaluationResult evaluation = evaluator.evaluate(validated, resolved.env(), pitCalc);

    return buildResponse(employee, month, resolved, validated, evaluation);
  }

  private record ResolvedInputs(
      Map<String, BigDecimal> env,
      Map<String, String> sources,
      String timesheetStatus,
      EffectiveTables tables) {}

  private ResolvedInputs resolveInputs(
      CallerAccess caller,
      UUID companyId,
      UUID employeeId,
      YearMonth month,
      Map<String, BigDecimal> overrides) {
    Map<String, BigDecimal> env = new LinkedHashMap<>();
    Map<String, String> sources = new LinkedHashMap<>();
    final String timesheetStatus =
        populateAttendanceVariables(companyId, employeeId, month, env, sources);
    EffectiveTables tables = taxTables.findEffectiveTables(companyId, month);
    populateConfigVariables(companyId, tables, env, sources);
    populateSalaryVariables(caller, companyId, employeeId, month, env, sources);
    applyManualOverrides(overrides, env, sources);
    return new ResolvedInputs(env, sources, timesheetStatus, tables);
  }

  private void populateSalaryVariables(
      CallerAccess caller,
      UUID companyId,
      UUID employeeId,
      YearMonth month,
      Map<String, BigDecimal> env,
      Map<String, String> sources) {
    if (!caller.canViewSensitive(companyId)) {
      return;
    }
    Optional<EmployeeSalary> effective =
        employeeSalaries.findEffective(companyId, employeeId, month.atEndOfMonth());
    if (effective.isEmpty()) {
      return;
    }
    EmployeeSalary s = effective.get();
    put(env, sources, "luong_co_ban", BigDecimal.valueOf(s.getBaseSalary()), "SALARY");
    put(env, sources, "luong_dong_bh", BigDecimal.valueOf(s.getInsuranceSalary()), "SALARY");
    put(env, sources, "phu_cap", BigDecimal.valueOf(s.getTaxableAllowance()), "SALARY");
    put(
        env,
        sources,
        "phu_cap_khong_chiu_thue",
        BigDecimal.valueOf(s.getNonTaxableAllowance()),
        "SALARY");
    put(env, sources, "so_nguoi_phu_thuoc", BigDecimal.valueOf(s.getDependentsCount()), "SALARY");
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            AuditAction.VIEW_SENSITIVE,
            EmployeeSalaryService.ENTITY_TYPE,
            employeeId,
            SALARY_DRY_RUN_FIELDS));
  }

  private EmployeeSummary loadScopedEmployee(CallerAccess caller, UUID companyId, UUID employeeId) {
    EmployeeSummary emp =
        employees
            .summary(employeeId)
            .orElseThrow(
                () -> new BusinessException(CommonErrorCode.NOT_FOUND, "Employee not found"));
    guard.checkEmployeeReachable(caller, companyId, emp);
    return emp;
  }

  private ValidatedFormulaSet resolveFormulaSet(UUID companyId, DryRunRequest request) {
    if (request.items() != null && !request.items().isEmpty()) {
      List<FormulaItemSpec> specs =
          request.items().stream()
              .map(r ->
                  new FormulaItemSpec(
                      r.code(), r.name(), r.kind(), r.displayOrder(), r.expression()))
              .toList();
      return validator.validate(specs);
    }
    FormulaSet set =
        request.formulaSetId() != null
            ? formulaSets
                .findByIdAndCompanyId(request.formulaSetId(), companyId)
                .orElseThrow(() ->
                    new BusinessException(
                        PayrollErrorCode.FORMULA_SET_NOT_FOUND, "Formula set not found"))
            : formulaSets
                .findByCompanyIdAndActiveTrue(companyId)
                .orElseThrow(() ->
                    new BusinessException(
                        PayrollErrorCode.FORMULA_SET_NOT_FOUND,
                        "Company has no active payroll formula set"));
    List<FormulaItemSpec> specs =
        json.readValue(set.getItemsJson(), ITEMS_TYPE).stream()
            .map(i ->
                new FormulaItemSpec(i.code(), i.name(), i.kind(), i.displayOrder(), i.expression()))
            .toList();
    return validator.validate(specs);
  }

  private String populateAttendanceVariables(
      UUID companyId,
      UUID employeeId,
      YearMonth month,
      Map<String, BigDecimal> env,
      Map<String, String> sources) {
    Optional<EmployeeTimesheetSummary> summary =
        attendance.employeeMonthSummary(companyId, employeeId, month);
    if (summary.isPresent()) {
      EmployeeTimesheetSummary s = summary.get();
      put(env, sources, "cong_chuan", s.standardUnits(), "ATTENDANCE");
      put(env, sources, "cong_thuc_te", s.workUnits(), "ATTENDANCE");
      put(env, sources, "cong_huong_luong", s.paidUnits(), "ATTENDANCE");
      put(env, sources, "cong_phep", s.annualLeaveUnits(), "ATTENDANCE");
      put(env, sources, "cong_le", s.holidayUnits(), "ATTENDANCE");
      put(env, sources, "cong_khong_luong", s.unpaidUnits(), "ATTENDANCE");
      put(env, sources, "so_phut_di_muon", BigDecimal.valueOf(s.lateMinutes()), "ATTENDANCE");
      put(env, sources, "so_phut_ve_som", BigDecimal.valueOf(s.earlyMinutes()), "ATTENDANCE");
      put(env, sources, "gio_lam_them_ngay_thuong", s.overtimeWeekdayHours(), "ATTENDANCE");
      put(env, sources, "gio_lam_them_ngay_nghi", s.overtimeWeeklyOffHours(), "ATTENDANCE");
      put(env, sources, "gio_lam_them_ngay_le", s.overtimeHolidayHours(), "ATTENDANCE");
      return s.timesheetStatus();
    }
    int stdDays = attendance.standardWorkdays(companyId, month);
    put(env, sources, "cong_chuan", BigDecimal.valueOf(stdDays), "ATTENDANCE");
    return "NONE";
  }

  private void populateConfigVariables(
      UUID companyId,
      EffectiveTables tables,
      Map<String, BigDecimal> env,
      Map<String, String> sources) {
    OvertimeRatesDto ot = overtimeRates.ratesForCompany(companyId);
    put(env, sources, "he_so_ot_ngay_thuong", rateRatio(ot.weekdayRate()), "CONFIG");
    put(env, sources, "he_so_ot_ngay_nghi", rateRatio(ot.weeklyOffRate()), "CONFIG");
    put(env, sources, "he_so_ot_ngay_le", rateRatio(ot.holidayRate()), "CONFIG");
    if (tables.insuranceRow() != null) {
      InsurancePayload ins = taxTables.readInsurance(tables.insuranceRow());
      for (InsuranceItemPayload item : ins.items()) {
        applyInsuranceVar(item, env, sources);
      }
    }
    if (tables.deductionRow() != null) {
      FamilyDeductionPayload ded = taxTables.readFamilyDeduction(tables.deductionRow());
      put(env, sources, "giam_tru_ban_than", ded.selfDeduction(), "CONFIG");
      put(env, sources, "giam_tru_phu_thuoc", ded.dependentDeduction(), "CONFIG");
    }
  }

  private static void applyInsuranceVar(
      InsuranceItemPayload item, Map<String, BigDecimal> env, Map<String, String> sources) {
    BigDecimal ratio = item.employeeRatePct().divide(HUNDRED, 4, RoundingMode.HALF_UP);
    switch (item.code()) {
      case "BHXH" -> {
        put(env, sources, "ty_le_bhxh_nld", ratio, "CONFIG");
        put(env, sources, "tran_bhxh_bhyt", item.capAmount(), "CONFIG");
      }
      case "BHYT" -> {
        put(env, sources, "ty_le_bhyt_nld", ratio, "CONFIG");
        put(env, sources, "tran_bhyt", item.capAmount(), "CONFIG");
      }
      case "BHTN" -> {
        put(env, sources, "ty_le_bhtn_nld", ratio, "CONFIG");
        put(env, sources, "tran_bhtn", item.capAmount(), "CONFIG");
      }
      default -> {
        // validated earlier
      }
    }
  }

  private static void applyManualOverrides(
      Map<String, BigDecimal> overrides, Map<String, BigDecimal> env, Map<String, String> sources) {
    if (overrides != null) {
      overrides.forEach((code, value) -> {
        if (value != null && SystemVariables.isSystemVariable(code)) {
          put(env, sources, code, value, "MANUAL");
        }
      });
    }
    for (SystemVariables.VariableDef def : SystemVariables.ALL) {
      if (!env.containsKey(def.code())) {
        put(env, sources, def.code(), BigDecimal.ZERO, "DEFAULT");
      }
    }
  }

  private static void requireEffectiveConfigTables(
      ValidatedFormulaSet validated, ResolvedInputs resolved, YearMonth month) {
    for (String ref : FormulaSetValidator.referencedVariables(validated)) {
      if ("MANUAL".equals(resolved.sources().get(ref))) {
        continue;
      }
      if (SystemVariables.INSURANCE_CONFIG_CODES.contains(ref)
          && resolved.tables().insuranceRow() == null) {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective INSURANCE table for month " + month,
            Map.of("tableType", "INSURANCE", "month", month.toString()));
      }
      if (SystemVariables.DEDUCTION_CONFIG_CODES.contains(ref)
          && resolved.tables().deductionRow() == null) {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective FAMILY_DEDUCTION table for month " + month,
            Map.of("tableType", "FAMILY_DEDUCTION", "month", month.toString()));
      }
    }
  }

  private UnaryOperator<BigDecimal> buildPitCalculator(EffectiveTables tables, YearMonth month) {
    if (tables.pitRow() == null) {
      return x -> {
        throw new BusinessException(
            PayrollErrorCode.TAX_TABLE_MISSING,
            "No effective PIT bracket table for month " + month,
            Map.of("tableType", "PIT_BRACKET", "month", month.toString()));
      };
    }
    PitPayload pit = taxTables.readPit(tables.pitRow());
    return taxable -> taxCalculator.progressivePit(taxable, pit.brackets());
  }

  private static DryRunResponse buildResponse(
      EmployeeSummary employee,
      YearMonth month,
      ResolvedInputs resolved,
      ValidatedFormulaSet validated,
      EvaluationResult evaluation) {
    List<VariableValueDto> vars =
        SystemVariables.ALL.stream()
            .map(def ->
                new VariableValueDto(
                    def.code(),
                    def.label(),
                    resolved.env().getOrDefault(def.code(), BigDecimal.ZERO),
                    resolved.sources().getOrDefault(def.code(), "DEFAULT")))
            .toList();

    List<ItemValueDto> itemValues = new ArrayList<>(validated.items().size());
    for (ValidatedItem item : validated.items()) {
      ItemResult res = evaluation.byCode().get(item.code());
      itemValues.add(
          new ItemValueDto(
              item.code(),
              item.name(),
              item.kind(),
              item.displayOrder(),
              item.expression(),
              res.inputsUsed(),
              res.amount()));
    }
    return new DryRunResponse(
        employee.id(),
        employee.code(),
        employee.fullName(),
        month.toString(),
        resolved.timesheetStatus(),
        vars,
        itemValues);
  }

  private static void put(
      Map<String, BigDecimal> env,
      Map<String, String> sources,
      String code,
      BigDecimal value,
      String source) {
    env.put(code, value);
    sources.put(code, source);
  }

  private static BigDecimal rateRatio(int percent) {
    return BigDecimal.valueOf(percent).divide(HUNDRED, 4, RoundingMode.HALF_UP);
  }
}
