package vn.hrmpig.workflow.internal.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.RequestStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/** Full view of a request with its frozen values and approval timeline (US-13, US-14). */
public record RequestResponse(
    UUID id,
    UUID companyId,
    UUID requestTypeId,
    String typeName,
    RequestTypeTemplate templateCode,
    UUID submitterEmployeeId,
    UUID submitterAccountId,
    String submitterName,
    RequestStatus status,
    Integer currentStep,
    LocalDate fromDate,
    LocalDate toDate,
    BigDecimal days,
    Instant submittedAt,
    Instant decidedAt,
    long version,
    BigDecimal submitterRemainingLeave,
    Integer quotaSeq,
    Integer quotaLimit,
    String revokeReason,
    String revokedByName,
    List<RequestValueResponse> values,
    List<RequestStepResponse> steps) {}
