package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;

/** Payload to send a request (US-13). */
public record SubmitRequestRequest(
    @NotNull UUID requestTypeId, @Size(max = 30) Map<UUID, @Size(max = 1000) String> values) {}
