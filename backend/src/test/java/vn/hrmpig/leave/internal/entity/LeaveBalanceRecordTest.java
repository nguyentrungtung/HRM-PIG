package vn.hrmpig.leave.internal.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** A refund gives back exactly the carry-over / current-year split it took (TASK-036 review). */
class LeaveBalanceRecordTest {

  private final LeaveBalanceRecord record =
      new LeaveBalanceRecord(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), 2026);

  @Test
  void refundWithKnownSplitReversesTheDeduction() {
    record.recordDeduction(BigDecimal.ZERO, new BigDecimal("5"));
    record.recordDeduction(new BigDecimal("1"), BigDecimal.ZERO);

    record.recordRefund(BigDecimal.ONE, BigDecimal.ONE);

    assertThat(record.getCarriedOverUsed()).isEqualByComparingTo("0");
    assertThat(record.getUsed()).isEqualByComparingTo("5");
  }

  @Test
  void refundOfSplitDeductionReturnsBothParts() {
    record.recordDeduction(new BigDecimal("1"), new BigDecimal("1"));

    record.recordRefund(new BigDecimal("2"), BigDecimal.ONE);

    assertThat(record.getCarriedOverUsed()).isEqualByComparingTo("0");
    assertThat(record.getUsed()).isEqualByComparingTo("0");
  }

  @Test
  void refundWithoutSplitGivesTheCurrentYearBackFirst() {
    record.recordDeduction(new BigDecimal("2"), new BigDecimal("1"));

    record.recordRefund(new BigDecimal("2"), null);

    assertThat(record.getUsed()).isEqualByComparingTo("0");
    assertThat(record.getCarriedOverUsed()).isEqualByComparingTo("1");
  }
}
