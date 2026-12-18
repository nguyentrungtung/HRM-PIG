package vn.hrmpig.payroll.internal.dto;

import java.util.List;
import vn.hrmpig.payroll.OvertimeRatesDto;

/**
 * Immutable calculation configuration snapshot persisted in {@code pay_run.config_snapshot} so
 * recalculating or auditing a payroll run uses the exact rules locked for the period (BR-26,
 * BR-28).
 */
public record PayrollConfigSnapshot(
    int formulaVersion,
    List<FormulaItemResponse> items,
    InsurancePayload insurance,
    PitPayload pit,
    FamilyDeductionPayload familyDeduction,
    OvertimeRatesDto overtimeRates) {

  /** Copies items list defensively. */
  public PayrollConfigSnapshot {
    items = items == null ? List.of() : List.copyOf(items);
  }
}
