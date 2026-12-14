package vn.hrmpig.advance.internal.dto;

import java.time.Instant;
import java.util.List;

/** Workflow approval step view inside an advance detail. */
public record AdvanceStepResponse(
    int position,
    String kind,
    String state,
    List<String> approverNames,
    String decidedByName,
    Instant decidedAt,
    String reason) {}
