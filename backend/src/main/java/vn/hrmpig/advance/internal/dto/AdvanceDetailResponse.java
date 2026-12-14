package vn.hrmpig.advance.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.advance.internal.entity.AdvanceCategory;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;
import vn.hrmpig.advance.internal.entity.PaymentMethod;

/** Full advance view including workflow timeline and settlement lines. */
public record AdvanceDetailResponse(
    UUID id,
    UUID companyId,
    String code,
    UUID workflowRequestId,
    UUID submitterEmployeeId,
    UUID submitterAccountId,
    String submitterName,
    AdvanceCategory category,
    String purpose,
    long requestedAmount,
    LocalDate neededDate,
    String note,
    AdvanceStatus status,
    boolean overdue,
    String rejectionReason,
    Long disbursedAmount,
    LocalDate disbursedDate,
    PaymentMethod disbursementMethod,
    String disbursedByName,
    String disbursementNote,
    LocalDate settlementDueDate,
    Long totalSpent,
    Long differenceAmount,
    Instant settlementSubmittedAt,
    String returnReason,
    Instant settledAt,
    String settledByName,
    PaymentMethod settlementMethod,
    String settlementNote,
    Instant createdAt,
    long version,
    List<SettlementLineResponse> lines,
    List<AdvanceStepResponse> steps) {}
