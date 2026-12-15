package vn.hrmpig.workflow.internal.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/** Row of "My requests" or "Pending my approval" (US-13, US-14). */
public record RequestSummaryResponse(
    UUID id,
    UUID requestTypeId,
    String typeName,
    RequestTypeTemplate templateCode,
    UUID submitterEmployeeId,
    String submitterName,
    RequestStatus status,
    Integer currentStep,
    int totalSteps,
    LocalDate fromDate,
    LocalDate toDate,
    BigDecimal days,
    Instant submittedAt,
    Instant decidedAt,
    long version,
    BigDecimal submitterRemainingLeave,
    Integer quotaSeq,
    Integer quotaLimit) {}
