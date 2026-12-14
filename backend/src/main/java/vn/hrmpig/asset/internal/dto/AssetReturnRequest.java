package vn.hrmpig.asset.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.asset.internal.entity.AssetCondition;

/** Take an asset back. */
public record AssetReturnRequest(
    @NotNull AssetCondition condition, @NotNull LocalDate date, @Size(max = 500) String note) {}
