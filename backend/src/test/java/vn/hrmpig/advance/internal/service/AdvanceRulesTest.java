package vn.hrmpig.advance.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.hrmpig.advance.internal.dto.SettlementLineRequest;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.shared.BusinessException;

/** Unit tests for pure advance & settlement rules (BR-45, AC4, AC7, AC10, AC13). */
class AdvanceRulesTest {

  @Test
  void computesDueDateFromDisbursedDateAndConfiguredDays() {
    assertThat(AdvanceRules.dueDate(LocalDate.of(2026, 1, 5), 15))
        .isEqualTo(LocalDate.of(2026, 1, 20));
    assertThat(AdvanceRules.dueDate(LocalDate.of(2026, 1, 5), 30))
        .isEqualTo(LocalDate.of(2026, 2, 4));
  }

  @Test
  void computesSettlementTotalsAndDifference() {
    long total = AdvanceRules.totalSpent(List.of(1_200_000L, 650_000L));
    assertThat(total).isEqualTo(1_850_000L);
    assertThat(AdvanceRules.difference(2_000_000L, total)).isEqualTo(150_000L);
    assertThat(AdvanceRules.difference(2_000_000L, 2_300_000L)).isEqualTo(-300_000L);
  }

  @Test
  void rejectsSettlementLineMissingBothReceiptAndReason() {
    List<SettlementLineRequest> lines =
        List.of(
            new SettlementLineRequest(
                "Giấy A4", LocalDate.of(2026, 1, 6), 500_000L, UUID.randomUUID(), null),
            new SettlementLineRequest("Bút bi", LocalDate.of(2026, 1, 6), 100_000L, null, "   "));

    assertThatThrownBy(() -> AdvanceRules.validateLines(lines))
        .isInstanceOfSatisfying(
            BusinessException.class,
            ex -> {
              assertThat(ex.getErrorCode())
                  .isEqualTo(AdvanceErrorCode.ADVANCE_RECEIPT_OR_REASON_REQUIRED);
              assertThat(ex.getProperties()).containsEntry("line", 2);
            });
  }

  @Test
  void enforcesAllowedStateTransitions() {
    assertThat(AdvanceRules.canCancel(AdvanceStatus.PENDING_APPROVAL)).isTrue();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.PENDING_DISBURSEMENT)).isTrue();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.DISBURSED)).isFalse();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.PENDING_CONFIRMATION)).isFalse();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.SETTLED)).isFalse();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.REJECTED)).isFalse();
    assertThat(AdvanceRules.canCancel(AdvanceStatus.CANCELLED)).isFalse();

    assertThat(
            AdvanceRules.isOverdue(
                AdvanceStatus.DISBURSED, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 11)))
        .isTrue();
    assertThat(
            AdvanceRules.isOverdue(
                AdvanceStatus.DISBURSED, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 10)))
        .isFalse();
    assertThat(
            AdvanceRules.isOverdue(
                AdvanceStatus.SETTLED, LocalDate.of(2026, 1, 10), LocalDate.of(2026, 1, 20)))
        .isFalse();
  }
}
