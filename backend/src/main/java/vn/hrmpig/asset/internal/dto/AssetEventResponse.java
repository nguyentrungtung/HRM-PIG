package vn.hrmpig.asset.internal.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetEventAction;
import vn.hrmpig.asset.internal.entity.AssetStatus;

/** One history row of an asset. */
public record AssetEventResponse(
    UUID id,
    AssetEventAction action,
    AssetStatus status,
    UUID holderEmployeeId,
    String holderName,
    UUID locationUnitId,
    String locationNote,
    AssetCondition condition,
    LocalDate eventDate,
    String actorEmail,
    String note,
    Instant createdAt) {}
