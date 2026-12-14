package vn.hrmpig.advance.internal.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Submit or resubmit settlement lines (US-55). */
public record SubmitSettlementRequest(
    @NotEmpty @Size(max = 50) List<@Valid SettlementLineRequest> lines, Long version) {}
