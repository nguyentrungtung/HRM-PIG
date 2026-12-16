package vn.hrmpig.document.internal.dto;

import java.util.UUID;

/** Document type catalog entry. */
public record DocumentTypeResponse(
    UUID id,
    UUID companyId,
    String code,
    String name,
    boolean sensitive,
    boolean requiresExpiry,
    boolean mandatory,
    boolean active) {}
