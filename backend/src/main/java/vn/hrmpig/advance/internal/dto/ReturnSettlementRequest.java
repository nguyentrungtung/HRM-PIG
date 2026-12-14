package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Return a settlement to the submitter with a mandatory reason (US-55 AC5). */
public record ReturnSettlementRequest(@NotBlank @Size(max = 500) String reason, Long version) {}
