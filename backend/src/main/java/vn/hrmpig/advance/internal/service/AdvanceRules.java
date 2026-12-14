package vn.hrmpig.advance.internal.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import vn.hrmpig.advance.internal.dto.SettlementLineRequest;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.shared.BusinessException;

/** Pure business rules for purchasing advances and settlements (BR-45, US-54, US-55). */
final class AdvanceRules {

  private AdvanceRules() {}

  static LocalDate dueDate(LocalDate disbursedDate, int settlementDays) {
    return disbursedDate.plusDays(settlementDays);
  }

  static long totalSpent(List<Long> amounts) {
    return amounts.stream().mapToLong(Long::longValue).sum();
  }

  static long difference(long disbursedAmount, long totalSpent) {
    return disbursedAmount - totalSpent;
  }

  static void validateLines(List<SettlementLineRequest> lines) {
    for (int i = 0; i < lines.size(); i++) {
      SettlementLineRequest line = lines.get(i);
      boolean hasReceipt = line.receiptAttachmentId() != null;
      boolean hasReason = line.noReceiptReason() != null && !line.noReceiptReason().isBlank();
      if (!hasReceipt && !hasReason) {
        throw new BusinessException(
            AdvanceErrorCode.ADVANCE_RECEIPT_OR_REASON_REQUIRED,
            "Each settlement line requires a receipt or a reason",
            Map.of("line", i + 1));
      }
    }
  }

  static boolean canCancel(AdvanceStatus status) {
    return status == AdvanceStatus.PENDING_APPROVAL || status == AdvanceStatus.PENDING_DISBURSEMENT;
  }

  static boolean canDisburse(AdvanceStatus status) {
    return status == AdvanceStatus.PENDING_DISBURSEMENT;
  }

  static boolean canSubmitSettlement(AdvanceStatus status) {
    return status == AdvanceStatus.DISBURSED;
  }

  static boolean canReturnOrConfirmSettlement(AdvanceStatus status) {
    return status == AdvanceStatus.PENDING_CONFIRMATION;
  }

  static boolean canCreateAsset(AdvanceStatus status) {
    return status == AdvanceStatus.PENDING_CONFIRMATION || status == AdvanceStatus.SETTLED;
  }

  static boolean isOverdue(AdvanceStatus status, LocalDate dueDate, LocalDate today) {
    return status == AdvanceStatus.DISBURSED && dueDate != null && today.isAfter(dueDate);
  }
}
