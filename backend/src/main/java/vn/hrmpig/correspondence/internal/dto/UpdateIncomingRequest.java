package vn.hrmpig.correspondence.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Request payload to update incoming letter metadata/scan while keeping number/year/register
 * immutable.
 */
public record UpdateIncomingRequest(
    @NotBlank @Size(max = 100) String originalNumber,
    @NotNull LocalDate documentDate,
    @NotNull LocalDate receivedDate,
    @NotBlank @Size(max = 255) String sender,
    @NotBlank @Size(max = 500) String subject,
    @Size(max = 2000) String content,
    UUID scanAttachmentId,
    @NotNull Long version) {}
