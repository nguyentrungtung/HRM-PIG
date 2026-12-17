package vn.hrmpig.payroll.internal.service.tax;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload.PitBracketPayload;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Pure validator and progressive personal income tax calculator for statutory payroll tables
 * (BR-28, US-32).
 */
@Component
public class TaxCalculator {

  private static final BigDecimal HUNDRED = new BigDecimal("100");
  private static final Set<String> INSURANCE_CODES = Set.of("BHXH", "BHYT", "BHTN");

  /**
   * Validates insurance items and returns a normalized payload with stripped codes: required
   * BHXH/BHYT/BHTN codes, rates 0..100, non-negative caps.
   */
  public InsurancePayload validateInsurance(InsurancePayload payload) {
    if (payload == null || payload.items() == null || payload.items().isEmpty()) {
      throw invalid("Insurance table must contain at least one item");
    }
    Set<String> seen = new HashSet<>();
    List<InsuranceItemPayload> normalized = new java.util.ArrayList<>(payload.items().size());
    for (InsuranceItemPayload item : payload.items()) {
      normalized.add(validateInsuranceItem(item, seen));
    }
    if (!seen.equals(INSURANCE_CODES)) {
      throw invalid("Insurance table must define BHXH, BHYT, and BHTN");
    }
    return new InsurancePayload(List.copyOf(normalized));
  }

  private static InsuranceItemPayload validateInsuranceItem(
      InsuranceItemPayload item, Set<String> seen) {
    if (item == null) {
      throw invalid("Insurance item must not be null");
    }
    String code = item.code() == null ? "" : item.code().strip();
    if (!INSURANCE_CODES.contains(code) || !seen.add(code)) {
      throw invalid("Insurance item code must be unique within BHXH, BHYT, BHTN: " + code);
    }
    checkPercent(item.employeeRatePct(), "Insurance rate");
    checkNonNegative(item.capAmount(), "Insurance cap");
    return new InsuranceItemPayload(code, item.employeeRatePct(), item.capAmount());
  }

  /**
   * Validates progressive PIT brackets: starts at 0, strictly contiguous without overlaps (AC7) or
   * gaps, rates 0..100, only the highest bracket open-ended ({@code toAmount == null}).
   */
  public List<PitBracketPayload> validatePit(PitPayload payload) {
    if (payload == null || payload.brackets().isEmpty()) {
      throw invalid("PIT table must contain at least one bracket");
    }
    List<PitBracketPayload> sorted =
        payload.brackets().stream()
            .sorted(Comparator.comparing(PitBracketPayload::fromAmount))
            .toList();
    if (sorted.getFirst().fromAmount() == null
        || sorted.getFirst().fromAmount().compareTo(BigDecimal.ZERO) != 0) {
      throw invalid("First PIT bracket must start at 0");
    }
    for (int i = 0; i < sorted.size(); i++) {
      validateSingleBracket(sorted.get(i), i == sorted.size() - 1);
      if (i > 0) {
        checkAdjacentBrackets(sorted.get(i - 1), sorted.get(i));
      }
    }
    return rebuildLevels(sorted);
  }

  private void validateSingleBracket(PitBracketPayload bracket, boolean isLast) {
    checkNonNegative(bracket.fromAmount(), "Bracket fromAmount");
    checkPercent(bracket.ratePct(), "Bracket ratePct");
    checkBracketBounds(bracket, isLast);
  }

  private static void checkBracketBounds(PitBracketPayload bracket, boolean isLast) {
    if (bracket.toAmount() == null) {
      if (!isLast) {
        throw new BusinessException(
            PayrollErrorCode.TAX_BRACKET_OVERLAP,
            "Only the highest PIT bracket may leave toAmount empty");
      }
      return;
    }
    if (isLast) {
      throw invalid("Highest PIT bracket must have an open upper bound (toAmount = null)");
    }
    if (bracket.toAmount().compareTo(bracket.fromAmount()) <= 0) {
      throw invalid("Bracket toAmount must be greater than fromAmount");
    }
  }

  private static void checkAdjacentBrackets(PitBracketPayload prev, PitBracketPayload next) {
    int cmp = next.fromAmount().compareTo(prev.toAmount());
    if (cmp < 0) {
      throw new BusinessException(
          PayrollErrorCode.TAX_BRACKET_OVERLAP,
          "PIT brackets overlap between " + prev.toAmount() + " and " + next.fromAmount());
    }
    if (cmp > 0) {
      throw new BusinessException(
          PayrollErrorCode.TAX_BRACKET_GAP,
          "PIT brackets have a gap between " + prev.toAmount() + " and " + next.fromAmount());
    }
  }

  private static List<PitBracketPayload> rebuildLevels(List<PitBracketPayload> sorted) {
    return java.util.stream.IntStream.range(0, sorted.size())
        .mapToObj(i -> {
          PitBracketPayload b = sorted.get(i);
          return new PitBracketPayload(i + 1, b.fromAmount(), b.toAmount(), b.ratePct());
        })
        .toList();
  }

  /** Validates family deductions: both amounts non-negative. */
  public void validateFamilyDeduction(FamilyDeductionPayload payload) {
    if (payload == null) {
      throw invalid("Family deduction payload is required");
    }
    checkNonNegative(payload.selfDeduction(), "selfDeduction");
    checkNonNegative(payload.dependentDeduction(), "dependentDeduction");
  }

  /** Calculates progressive personal income tax for {@code taxableIncome}. */
  public BigDecimal progressivePit(BigDecimal taxableIncome, List<PitBracketPayload> brackets) {
    if (taxableIncome == null || taxableIncome.compareTo(BigDecimal.ZERO) <= 0) {
      return BigDecimal.ZERO;
    }
    BigDecimal tax = BigDecimal.ZERO;
    for (PitBracketPayload b : brackets) {
      if (taxableIncome.compareTo(b.fromAmount()) <= 0) {
        break;
      }
      BigDecimal upper = b.toAmount() == null ? taxableIncome : taxableIncome.min(b.toAmount());
      BigDecimal slice = upper.subtract(b.fromAmount());
      if (slice.compareTo(BigDecimal.ZERO) > 0) {
        tax = tax.add(slice.multiply(b.ratePct()).divide(HUNDRED, 4, RoundingMode.HALF_UP));
      }
    }
    return tax;
  }

  private static void checkPercent(BigDecimal value, String field) {
    if (value == null || value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(HUNDRED) > 0) {
      throw invalid(field + " must be between 0 and 100");
    }
  }

  private static void checkNonNegative(BigDecimal value, String field) {
    if (value == null || value.compareTo(BigDecimal.ZERO) < 0) {
      throw invalid(field + " must be non-negative");
    }
  }

  private static BusinessException invalid(String message) {
    return new BusinessException(PayrollErrorCode.TAX_BRACKET_INVALID, message);
  }
}
