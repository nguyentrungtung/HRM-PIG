package vn.hrmpig.payroll.internal.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.payroll.EffectiveEmployeeSalary;
import vn.hrmpig.payroll.EffectiveTaxTablesDto;
import vn.hrmpig.payroll.EffectiveTaxTablesDto.FamilyDeductionTable;
import vn.hrmpig.payroll.EffectiveTaxTablesDto.InsuranceLine;
import vn.hrmpig.payroll.EffectiveTaxTablesDto.InsuranceTable;
import vn.hrmpig.payroll.EffectiveTaxTablesDto.PitBracket;
import vn.hrmpig.payroll.EffectiveTaxTablesDto.PitTable;
import vn.hrmpig.payroll.OvertimeRatesDto;
import vn.hrmpig.payroll.PayrollFacade;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemResponse;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.repository.PayslipRepository;
import vn.hrmpig.payroll.internal.service.TaxTableService.EffectiveTables;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator.EvaluationResult;
import vn.hrmpig.payroll.internal.service.formula.FormulaEvaluator.ItemResult;
import vn.hrmpig.payroll.internal.service.formula.FormulaItemSpec;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedFormulaSet;
import vn.hrmpig.payroll.internal.service.formula.FormulaSetValidator.ValidatedItem;
import vn.hrmpig.payroll.internal.service.tax.TaxCalculator;
import vn.hrmpig.shared.BusinessException;

/** Delegates public payroll queries and evaluations for downstream modules (TASK-075, TASK-076). */
@Service
class PayrollFacadeImpl implements PayrollFacade {

  private static final TypeReference<List<FormulaItemResponse>> ITEMS_TYPE =
      new TypeReference<>() {};

  private final FormulaSetRepository formulaSets;
  private final PayslipRepository payslips;
  private final TaxTableService taxTables;
  private final OvertimeRateService overtimeRates;
  private final EmployeeSalaryService employeeSalaries;
  private final FormulaSetValidator validator;
  private final FormulaEvaluator evaluator;
  private final TaxCalculator taxCalculator;
  private final JsonMapper json;

  @SuppressWarnings("PMD.ExcessiveParameterList")
  PayrollFacadeImpl(
      FormulaSetRepository formulaSets,
      PayslipRepository payslips,
      TaxTableService taxTables,
      OvertimeRateService overtimeRates,
      EmployeeSalaryService employeeSalaries,
      FormulaSetValidator validator,
      FormulaEvaluator evaluator,
      TaxCalculator taxCalculator,
      JsonMapper json) {
    this.formulaSets = formulaSets;
    this.payslips = payslips;
    this.taxTables = taxTables;
    this.overtimeRates = overtimeRates;
    this.employeeSalaries = employeeSalaries;
    this.validator = validator;
    this.evaluator = evaluator;
    this.taxCalculator = taxCalculator;
    this.json = json;
  }

  @Override
  @Transactional(readOnly = true)
  public EffectiveTaxTablesDto effectiveTaxTables(UUID companyId, YearMonth month) {
    EffectiveTables tables = taxTables.findEffectiveTables(companyId, month);
    InsuranceTable ins =
        tables.insuranceRow() == null
            ? null
            : toInsuranceDto(
                tables.insuranceRow().getEffectiveFrom(),
                taxTables.readInsurance(tables.insuranceRow()));
    PitTable pit =
        tables.pitRow() == null
            ? null
            : toPitDto(tables.pitRow().getEffectiveFrom(), taxTables.readPit(tables.pitRow()));
    FamilyDeductionTable ded =
        tables.deductionRow() == null
            ? null
            : toDeductionDto(
                tables.deductionRow().getEffectiveFrom(),
                taxTables.readFamilyDeduction(tables.deductionRow()));
    return new EffectiveTaxTablesDto(ins, pit, ded);
  }

  @Override
  @Transactional(readOnly = true)
  public OvertimeRatesDto overtimeRates(UUID companyId) {
    return overtimeRates.ratesForCompany(companyId);
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<ActiveFormulaVersion> activeFormulaVersion(UUID companyId) {
    return formulaSets
        .findByCompanyIdAndActiveTrue(companyId)
        .map(f -> new ActiveFormulaVersion(f.getId(), f.getVersionNumber()));
  }

  @Override
  @Transactional(readOnly = true)
  public List<EvaluatedLine> evaluateFormulaSet(
      UUID companyId, UUID formulaSetId, YearMonth month, Map<String, BigDecimal> variables) {
    FormulaSet set =
        formulaSets
            .findByIdAndCompanyId(formulaSetId, companyId)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.FORMULA_SET_NOT_FOUND, "Formula set not found"));
    List<FormulaItemSpec> specs =
        json.readValue(set.getItemsJson(), ITEMS_TYPE).stream()
            .map(i ->
                new FormulaItemSpec(i.code(), i.name(), i.kind(), i.displayOrder(), i.expression()))
            .toList();
    ValidatedFormulaSet validated = validator.validate(specs);
    EffectiveTables tables = taxTables.findEffectiveTables(companyId, month);
    UnaryOperator<BigDecimal> pitCalc =
        tables.pitRow() == null
            ? null
            : taxable ->
                taxCalculator.progressivePit(
                    taxable, taxTables.readPit(tables.pitRow()).brackets());
    EvaluationResult eval = evaluator.evaluate(validated, variables, pitCalc);
    return validated.items().stream()
        .map(item -> toEvaluatedLine(item, eval.byCode().get(item.code())))
        .toList();
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<EffectiveEmployeeSalary> effectiveSalary(
      UUID companyId, UUID employeeId, LocalDate asOf) {
    return employeeSalaries
        .findEffective(companyId, employeeId, asOf)
        .map(s ->
            new EffectiveEmployeeSalary(
                s.getId(),
                s.getEmployeeId(),
                s.getEffectiveFrom(),
                s.getBaseSalary(),
                s.getInsuranceSalary(),
                s.getTaxableAllowance(),
                s.getNonTaxableAllowance(),
                s.getDependentsCount()));
  }

  @Override
  @Transactional(readOnly = true)
  public List<UUID> payslipRecipientAccountIds(UUID companyId, UUID runId) {
    return payslips.findRecipientAccountIds(companyId, runId);
  }

  private static EvaluatedLine toEvaluatedLine(ValidatedItem item, ItemResult res) {
    return new EvaluatedLine(
        item.code(), item.name(), item.kind().name(), item.displayOrder(), res.amount());
  }

  private static InsuranceTable toInsuranceDto(
      java.time.LocalDate effectiveFrom, InsurancePayload payload) {
    return new InsuranceTable(
        effectiveFrom,
        payload.items().stream()
            .map(i -> new InsuranceLine(i.code(), i.employeeRatePct(), i.capAmount()))
            .toList());
  }

  private static PitTable toPitDto(java.time.LocalDate effectiveFrom, PitPayload payload) {
    return new PitTable(
        effectiveFrom,
        payload.brackets().stream()
            .map(b -> new PitBracket(b.level(), b.fromAmount(), b.toAmount(), b.ratePct()))
            .toList());
  }

  private static FamilyDeductionTable toDeductionDto(
      java.time.LocalDate effectiveFrom, FamilyDeductionPayload payload) {
    return new FamilyDeductionTable(
        effectiveFrom, payload.selfDeduction(), payload.dependentDeduction());
  }
}
