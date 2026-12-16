package vn.hrmpig.payroll;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Statutory insurance, progressive PIT, and family deduction tables effective for a payroll month
 * (BR-28, US-32).
 */
public record EffectiveTaxTablesDto(
    InsuranceTable insurance, PitTable pit, FamilyDeductionTable familyDeduction) {

  /** Effective insurance rates and salary caps. */
  public record InsuranceTable(LocalDate effectiveFrom, List<InsuranceLine> items) {
    /** Copies items. */
    public InsuranceTable {
      items = List.copyOf(items);
    }
  }

  /** One insurance line. */
  public record InsuranceLine(String code, BigDecimal employeeRatePct, BigDecimal capAmount) {}

  /** Effective progressive PIT brackets. */
  public record PitTable(LocalDate effectiveFrom, List<PitBracket> brackets) {
    /** Copies brackets. */
    public PitTable {
      brackets = List.copyOf(brackets);
    }
  }

  /** One PIT bracket. */
  public record PitBracket(
      int level, BigDecimal fromAmount, BigDecimal toAmount, BigDecimal ratePct) {}

  /** Effective personal and dependent family deductions. */
  public record FamilyDeductionTable(
      LocalDate effectiveFrom, BigDecimal selfDeduction, BigDecimal dependentDeduction) {}
}
