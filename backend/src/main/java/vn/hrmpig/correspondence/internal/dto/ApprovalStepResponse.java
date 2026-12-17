package vn.hrmpig.correspondence.internal.dto;

import java.time.Instant;
import java.util.List;

/** Workflow approval timeline step shown on outgoing letter details. */
public record ApprovalStepResponse(
    int position,
    String kind,
    String state,
    List<String> approverNames,
    String decidedByName,
    Instant decidedAt,
    String reason) {}
