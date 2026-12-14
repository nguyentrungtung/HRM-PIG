package vn.hrmpig.advance.internal.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** One purchased item line in a settlement submission (US-55). */
public record SettlementLineRequest(
    @NotBlank @Size(max = 300) String description,
    @NotNull LocalDate purchaseDate,
    @NotNull @Min(1) Long amount,
    UUID receiptAttachmentId,
    @Size(max = 500) String noReceiptReason) {}
