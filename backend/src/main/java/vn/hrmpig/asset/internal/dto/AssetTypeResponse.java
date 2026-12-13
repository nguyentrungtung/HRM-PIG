package vn.hrmpig.asset.internal.dto;

import java.util.UUID;

/** An asset type. */
public record AssetTypeResponse(
    UUID id, UUID companyId, String name, String codePrefix, boolean active) {}
