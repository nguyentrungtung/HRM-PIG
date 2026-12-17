package vn.hrmpig.payroll.internal.service;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.FormulaItemResponse;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.PayrollConfigSnapshot;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.entity.FormulaSet;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunConfigRef;
import vn.hrmpig.payroll.internal.entity.PayrollRun.RunTotals;
import vn.hrmpig.payroll.internal.entity.Payslip;
import vn.hrmpig.payroll.internal.repository.FormulaSetRepository;
import vn.hrmpig.payroll.internal.service.TaxTableService.EffectiveTables;
import vn.hrmpig.shared.BusinessException;

/** Builds and validates immutable {@link PayrollConfigSnapshot} payloads for payroll runs. */
@Component
class PayrollConfigBuilder {

  private static final TypeReference<List<FormulaItemResponse>> ITEMS_TYPE =
      new TypeReference<>() {};

  private final FormulaSetRepository formulaSets;
  private final TaxTableService taxTables;
  private final OvertimeRateService overtimeRates;
  private final PayrollCalculationEngine engine;
  private final JsonMapper json;

  PayrollConfigBuilder(
      FormulaSetRepository formulaSets,
      TaxTableService taxTables,
      OvertimeRateService overtimeRates,
      PayrollCalculationEngine engine,
      JsonMapper json) {
    this.formulaSets = formulaSets;
    this.taxTables = taxTables;
    this.overtimeRates = overtimeRates;
    this.engine = engine;
    this.json = json;
  }

  /** Resolves active formula set and effective statutory tables, validating before persisting. */
  RunConfigRef buildAndValidate(
      UUID companyId, YearMonth month, UUID timesheetId, int timesheetVersion) {
    FormulaSet formulaSet =
        formulaSets
            .findByCompanyIdAndActiveTrue(companyId)
            .orElseThrow(() ->
                new BusinessException(
                    PayrollErrorCode.FORMULA_SET_NOT_FOUND,
                    "Company has no active payroll formula set"));
    List<FormulaItemResponse> items = json.readValue(formulaSet.getItemsJson(), ITEMS_TYPE);
    EffectiveTables tables = taxTables.findEffectiveTables(companyId, month);
    InsurancePayload ins =
        tables.insuranceRow() == null ? null : taxTables.readInsurance(tables.insuranceRow());
    PitPayload pit = tables.pitRow() == null ? null : taxTables.readPit(tables.pitRow());
    FamilyDeductionPayload ded =
        tables.deductionRow() == null ? null : taxTables.readFamilyDeduction(tables.deductionRow());
    PayrollConfigSnapshot snapshot =
        new PayrollConfigSnapshot(
            formulaSet.getVersionNumber(),
            items,
            ins,
            pit,
            ded,
            overtimeRates.ratesForCompany(companyId));
    engine.prepare(snapshot);
    return new RunConfigRef(
        timesheetId,
        timesheetVersion,
        formulaSet.getId(),
        formulaSet.getVersionNumber(),
        tables.insuranceRow() == null ? null : tables.insuranceRow().getId(),
        tables.pitRow() == null ? null : tables.pitRow().getId(),
        tables.deductionRow() == null ? null : tables.deductionRow().getId(),
        json.writeValueAsString(snapshot));
  }

  /** Reads a persisted {@link PayrollConfigSnapshot} from JSON. */
  PayrollConfigSnapshot readSnapshot(String snapshotJson) {
    return json.readValue(snapshotJson, PayrollConfigSnapshot.class);
  }

  /** Aggregates company-wide VND totals across all payslips in a run. */
  static RunTotals sumTotals(List<Payslip> payslips) {
    long gross = 0L;
    long insurance = 0L;
    long pit = 0L;
    long net = 0L;
    for (Payslip p : payslips) {
      gross += p.getGrossAmount();
      insurance += p.getInsuranceAmount();
      pit += p.getPitAmount();
      net += p.getNetAmount();
    }
    return new RunTotals(gross, insurance, pit, net);
  }
}
