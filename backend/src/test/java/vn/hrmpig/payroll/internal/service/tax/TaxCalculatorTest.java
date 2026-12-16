package vn.hrmpig.payroll.internal.service.tax;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.hrmpig.payroll.internal.dto.FamilyDeductionPayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload;
import vn.hrmpig.payroll.internal.dto.InsurancePayload.InsuranceItemPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload;
import vn.hrmpig.payroll.internal.dto.PitPayload.PitBracketPayload;
import vn.hrmpig.payroll.internal.service.PayrollErrorCode;
import vn.hrmpig.shared.BusinessException;

/**
 * Unit tests for {@link TaxCalculator}: PIT bracket overlap/gap validation and progressive tax
 * calculation (AC7, TC-07, TC-08, TC-11).
 */
class TaxCalculatorTest {

  private final TaxCalculator calculator = new TaxCalculator();

  @Test
  void rejectsOverlappingAndGappedPitBrackets() {
    PitPayload overlapping =
        new PitPayload(
            List.of(
                new PitBracketPayload(
                    1, BigDecimal.ZERO, new BigDecimal("5000000"), new BigDecimal("5")),
                new PitBracketPayload(
                    2, new BigDecimal("4000000"), new BigDecimal("10000000"), new BigDecimal("10")),
                new PitBracketPayload(3, new BigDecimal("10000000"), null, new BigDecimal("15"))));

    assertThatThrownBy(() -> calculator.validatePit(overlapping))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.TAX_BRACKET_OVERLAP));

    PitPayload gapped =
        new PitPayload(
            List.of(
                new PitBracketPayload(
                    1, BigDecimal.ZERO, new BigDecimal("5000000"), new BigDecimal("5")),
                new PitBracketPayload(2, new BigDecimal("6000000"), null, new BigDecimal("10"))));

    assertThatThrownBy(() -> calculator.validatePit(gapped))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.TAX_BRACKET_GAP));

    PitPayload nonZeroStart =
        new PitPayload(
            List.of(new PitBracketPayload(1, new BigDecimal("1000"), null, new BigDecimal("5"))));
    assertThatThrownBy(() -> calculator.validatePit(nonZeroStart))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.TAX_BRACKET_INVALID));
  }

  @Test
  void acceptsContiguousBracketsAndComputesProgressivePit() {
    PitPayload pit =
        new PitPayload(
            List.of(
                new PitBracketPayload(
                    1, BigDecimal.ZERO, new BigDecimal("5000000"), new BigDecimal("5")),
                new PitBracketPayload(
                    2, new BigDecimal("5000000"), new BigDecimal("10000000"), new BigDecimal("10")),
                new PitBracketPayload(
                    3,
                    new BigDecimal("10000000"),
                    new BigDecimal("18000000"),
                    new BigDecimal("15")),
                new PitBracketPayload(4, new BigDecimal("18000000"), null, new BigDecimal("20"))));

    calculator.validatePit(pit);

    // 12,000,000 -> 5M * 5% + 5M * 10% + 2M * 15% = 250,000 + 500,000 + 300,000 = 1,050,000
    assertThat(calculator.progressivePit(new BigDecimal("12000000"), pit.brackets()))
        .isEqualByComparingTo(new BigDecimal("1050000"));
    assertThat(calculator.progressivePit(BigDecimal.ZERO, pit.brackets()))
        .isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(calculator.progressivePit(new BigDecimal("-1000"), pit.brackets()))
        .isEqualByComparingTo(BigDecimal.ZERO);
  }

  @Test
  void validatesInsuranceAndFamilyDeductionBounds() {
    InsurancePayload validIns =
        new InsurancePayload(
            List.of(
                new InsuranceItemPayload("BHXH", new BigDecimal("8"), new BigDecimal("46800000")),
                new InsuranceItemPayload("BHYT", new BigDecimal("1.5"), new BigDecimal("46800000")),
                new InsuranceItemPayload("BHTN", new BigDecimal("1"), new BigDecimal("99200000"))));
    calculator.validateInsurance(validIns);

    InsurancePayload badRate =
        new InsurancePayload(
            List.of(
                new InsuranceItemPayload("BHXH", new BigDecimal("101"), BigDecimal.ZERO),
                new InsuranceItemPayload("BHYT", new BigDecimal("1.5"), BigDecimal.ZERO),
                new InsuranceItemPayload("BHTN", new BigDecimal("1"), BigDecimal.ZERO)));
    assertThatThrownBy(() -> calculator.validateInsurance(badRate))
        .isInstanceOf(BusinessException.class)
        .satisfies(ex ->
            assertThat(((BusinessException) ex).getErrorCode())
                .isEqualTo(PayrollErrorCode.TAX_BRACKET_INVALID));

    calculator.validateFamilyDeduction(
        new FamilyDeductionPayload(new BigDecimal("11000000"), new BigDecimal("4400000")));
  }

  @Test
  void normalizesPaddedInsuranceCodes() {
    InsurancePayload padded =
        new InsurancePayload(
            List.of(
                new InsuranceItemPayload(" BHXH ", new BigDecimal("8"), new BigDecimal("46800000")),
                new InsuranceItemPayload(
                    " BHYT", new BigDecimal("1.5"), new BigDecimal("20000000")),
                new InsuranceItemPayload(
                    "BHTN ", new BigDecimal("1"), new BigDecimal("99200000"))));

    InsurancePayload normalized = calculator.validateInsurance(padded);

    assertThat(normalized.items())
        .extracting(InsuranceItemPayload::code)
        .containsExactly("BHXH", "BHYT", "BHTN");
  }
}
