package vn.hrmpig.workflow.internal.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.ApproverKind;
import vn.hrmpig.workflow.internal.entity.StepState;

/** One step of a request's frozen route. */
public record RequestStepResponse(
    int position,
    ApproverKind kind,
    StepState state,
    String note,
    boolean companyHr,
    List<RequestApproverResponse> approvers,
    UUID decidedByAccountId,
    String decidedByName,
    Instant decidedAt,
    String reason) {}
