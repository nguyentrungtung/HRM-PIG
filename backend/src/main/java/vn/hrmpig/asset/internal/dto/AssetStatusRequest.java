package vn.hrmpig.asset.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import vn.hrmpig.asset.internal.entity.AssetStatusChange;

/** Mark broken, lost, repaired or disposed. */
public record AssetStatusRequest(
    @NotNull AssetStatusChange change, @NotNull LocalDate date, @Size(max = 500) String note) {}
