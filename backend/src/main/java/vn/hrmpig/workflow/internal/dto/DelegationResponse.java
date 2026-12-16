package vn.hrmpig.workflow.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.DelegationStatus;

/** One approval delegation record (US-15). */
@SuppressWarnings("PMD.ExcessiveParameterList")
public record DelegationResponse(
    UUID id,
    UUID delegatorAccountId,
    UUID delegatorEmployeeId,
    String delegatorName,
    UUID delegateAccountId,
    UUID delegateEmployeeId,
    String delegateName,
    LocalDate fromDate,
    LocalDate toDate,
    DelegationStatus status,
    Instant revokedAt,
    Instant createdAt) {}
