package vn.hrmpig.advance.internal.dto;

import java.time.LocalDate;
import java.util.UUID;

/** Settlement line view. */
public record SettlementLineResponse(
    UUID id,
    int position,
    String description,
    LocalDate purchaseDate,
    long amount,
    UUID receiptAttachmentId,
    String receiptName,
    String noReceiptReason,
    UUID assetId,
    String assetCode) {}
