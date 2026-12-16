package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request payload to update an editable outgoing draft with optimistic locking. */
public record UpdateOutgoingDraftRequest(
    @NotBlank @Size(max = 500) String subject,
    @Size(max = 2000) String content,
    @NotBlank @Size(max = 255) String recipient,
    UUID draftAttachmentId,
    @NotNull Long version) {}
