package vn.hrmpig.asset.internal.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Give an asset to an employee or place it at a unit: exactly one of the two. */
public record AssetAssignRequest(
    UUID employeeId,
    UUID unitId,
    @Size(max = 200) String locationNote,
    @NotNull LocalDate date,
    @Size(max = 500) String note) {}
