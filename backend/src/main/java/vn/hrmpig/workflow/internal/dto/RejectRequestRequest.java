package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Payload to reject a request (BR-11, AC6: reason required, at most 500 chars). */
public record RejectRequestRequest(@NotBlank @Size(max = 500) String reason, Long version) {}
