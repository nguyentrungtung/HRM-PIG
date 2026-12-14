package vn.hrmpig.asset.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

/** Create or edit an asset; an empty code on create means "generate one" (BR-31). */
public record AssetRequest(
    @NotNull UUID typeId,
    @Size(max = 40) @Pattern(regexp = "^[A-Za-z0-9._-]*$") String code,
    @NotBlank @Size(max = 200) String name,
    @Size(max = 100) String serial,
    @PositiveOrZero Long value,
    LocalDate purchaseDate,
    @Size(max = 200) String supplier,
    @Size(max = 5000) String note,
    @Size(max = 100) String sourceRef,
    Long version) {}
