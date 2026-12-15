package vn.hrmpig.leave.internal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import vn.hrmpig.leave.internal.service.LeaveCalculator.BalanceSnapshot;
import vn.hrmpig.leave.internal.service.LeaveCalculator.DeductionSplit;
import vn.hrmpig.leave.internal.service.LeaveCalculator.PolicySpec;
import vn.hrmpig.leave.internal.service.LeaveCalculator.StoredLedger;

/** Unit tests for {@link LeaveCalculator} (US-18 AC4, AC5, BR-13). */
class LeaveCalculatorTest {

  private static final PolicySpec DEFAULT_POLICY =
      new PolicySpec(new BigDecimal("12.0"), new BigDecimal("1.0"), 5, true, 3, 31);

  @Test
  void computesSeniorityBonusAndMonthlyHalfDayAccrual() {
    LocalDate hiredSixYearsAgo = LocalDate.of(2021, 1, 10);
    StoredLedger zero = StoredLedger.ZERO;

    BalanceSnapshot march =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hiredSixYearsAgo, 2027, LocalDate.of(2027, 3, 15), zero);
    BalanceSnapshot june =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hiredSixYearsAgo, 2027, LocalDate.of(2027, 6, 15), zero);
    BalanceSnapshot december =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hiredSixYearsAgo, 2027, LocalDate.of(2027, 12, 15), zero);
    PolicySpec upfront =
        new PolicySpec(new BigDecimal("12.0"), new BigDecimal("1.0"), 5, false, 3, 31);
    BalanceSnapshot januaryUpfront =
        LeaveCalculator.compute(upfront, hiredSixYearsAgo, 2027, LocalDate.of(2027, 1, 5), zero);

    assertThat(march.annualQuota()).isEqualByComparingTo("13.0");
    assertThat(march.entitled()).isEqualByComparingTo("3.5");
    assertThat(june.entitled()).isEqualByComparingTo("6.5");
    assertThat(december.entitled()).isEqualByComparingTo("13.0");
    assertThat(januaryUpfront.entitled()).isEqualByComparingTo("13.0");
  }

  @Test
  void accrualStopsAtTheLeavingMonthAndSkipsPausedMonths() {
    // TASK-036 Q10 and AC33
    LocalDate hired = LocalDate.of(2020, 1, 10);
    LocalDate december = LocalDate.of(2027, 12, 20);
    StoredLedger zero = StoredLedger.ZERO;
    BigDecimal full =
        LeaveCalculator.compute(DEFAULT_POLICY, hired, 2027, december, zero).entitled();
    BigDecimal untilJune =
        LeaveCalculator.compute(DEFAULT_POLICY, hired, 2027, LocalDate.of(2027, 6, 20), zero)
            .entitled();
    BigDecimal leftInJune =
        LeaveCalculator.compute(
                DEFAULT_POLICY,
                hired,
                2027,
                december,
                zero,
                new LeaveCalculator.Accrual(LocalDate.of(2027, 6, 10), Set.of()))
            .entitled();
    BigDecimal pausedNovember =
        LeaveCalculator.compute(
                DEFAULT_POLICY,
                hired,
                2027,
                december,
                zero,
                new LeaveCalculator.Accrual(null, Set.of(11)))
            .entitled();

    assertThat(leftInJune).isEqualByComparingTo(untilJune).isLessThan(full);
    assertThat(pausedNovember).isLessThan(full).isGreaterThan(untilJune);
    assertThat(
            LeaveCalculator.compute(
                    DEFAULT_POLICY, hired, 2027, december, zero, LeaveCalculator.Accrual.NONE)
                .entitled())
        .isEqualByComparingTo(full);
  }

  @Test
  void proratesMidYearHireByFifteenthCutoff() {
    LocalDate endOfYear = LocalDate.of(2027, 12, 20);
    StoredLedger zero = StoredLedger.ZERO;

    BalanceSnapshot onFifteenth =
        LeaveCalculator.compute(DEFAULT_POLICY, LocalDate.of(2027, 6, 15), 2027, endOfYear, zero);
    BalanceSnapshot afterFifteenth =
        LeaveCalculator.compute(DEFAULT_POLICY, LocalDate.of(2027, 6, 16), 2027, endOfYear, zero);
    BalanceSnapshot hiredNextYear =
        LeaveCalculator.compute(DEFAULT_POLICY, LocalDate.of(2028, 1, 5), 2027, endOfYear, zero);

    assertThat(onFifteenth.entitled()).isEqualByComparingTo("7.0");
    assertThat(afterFifteenth.entitled()).isEqualByComparingTo("6.0");
    assertThat(hiredNextYear.entitled()).isEqualByComparingTo("0.0");
    assertThat(hiredNextYear.annualQuota()).isEqualByComparingTo("0.0");
  }

  @Test
  void expiresUnusedCarryOverAfterConfiguredDeadline() {
    LocalDate hireDate = LocalDate.of(2024, 1, 2);
    StoredLedger unusedCarry =
        new StoredLedger(new BigDecimal("3.0"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
    StoredLedger partiallyUsedCarry =
        new StoredLedger(
            new BigDecimal("3.0"), new BigDecimal("1.0"), BigDecimal.ZERO, BigDecimal.ZERO);

    BalanceSnapshot onDeadlineUnused =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hireDate, 2027, LocalDate.of(2027, 3, 31), unusedCarry);
    BalanceSnapshot afterDeadlineUnused =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hireDate, 2027, LocalDate.of(2027, 4, 1), unusedCarry);
    BalanceSnapshot afterDeadlinePartial =
        LeaveCalculator.compute(
            DEFAULT_POLICY, hireDate, 2027, LocalDate.of(2027, 4, 1), partiallyUsedCarry);

    // On 31/03: 3.0 accrued + 3.0 carry-over = 6.0 remaining
    assertThat(onDeadlineUnused.carriedOver()).isEqualByComparingTo("3.0");
    assertThat(onDeadlineUnused.remaining()).isEqualByComparingTo("6.0");

    // On 01/04: unused carry-over drops to 0.0; April accrues month 4 -> 4.0 remaining
    assertThat(afterDeadlineUnused.carriedOver()).isEqualByComparingTo("0.0");
    assertThat(afterDeadlineUnused.remaining()).isEqualByComparingTo("4.0");

    // Partial carry-over used in Feb (1.0 day) does not eat into current year's 4.0 accrued days
    assertThat(afterDeadlinePartial.carriedOver()).isEqualByComparingTo("0.0");
    assertThat(afterDeadlinePartial.remaining()).isEqualByComparingTo("4.0");
    assertThat(afterDeadlinePartial.used()).isEqualByComparingTo("1.0");

    // Deducting 2.5 days before 31/03 consumes the remaining 2.0 carry-over first, then 0.5 current
    DeductionSplit beforeExpiry =
        LeaveCalculator.splitDeduction(
            DEFAULT_POLICY,
            2027,
            LocalDate.of(2027, 3, 20),
            partiallyUsedCarry,
            new BigDecimal("2.5"));
    assertThat(beforeExpiry.fromCarryOver()).isEqualByComparingTo("2.0");
    assertThat(beforeExpiry.fromCurrentYear()).isEqualByComparingTo("0.5");

    // Deducting on 01/04 consumes 0 from carry-over
    DeductionSplit afterExpiry =
        LeaveCalculator.splitDeduction(
            DEFAULT_POLICY,
            2027,
            LocalDate.of(2027, 4, 1),
            partiallyUsedCarry,
            new BigDecimal("1.5"));
    assertThat(afterExpiry.fromCarryOver()).isEqualByComparingTo("0.0");
    assertThat(afterExpiry.fromCurrentYear()).isEqualByComparingTo("1.5");
  }
}
