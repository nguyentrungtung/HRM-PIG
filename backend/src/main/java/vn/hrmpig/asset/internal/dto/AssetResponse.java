package vn.hrmpig.asset.internal.dto;

import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.asset.internal.entity.AssetStatus;

/** An asset with its holder or location. */
public record AssetResponse(
    UUID id,
    UUID companyId,
    UUID typeId,
    String typeName,
    String code,
    String name,
    String serial,
    Long value,
    LocalDate purchaseDate,
    String supplier,
    AssetStatus status,
    UUID holderEmployeeId,
    String holderName,
    String holderCode,
    UUID locationUnitId,
    String locationNote,
    LocalDate since,
    boolean hasPhoto,
    String note,
    String sourceRef,
    long version) {}
