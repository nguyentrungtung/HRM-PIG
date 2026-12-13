package vn.hrmpig.asset.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Create or update an asset type; {@code active} only on update (null keeps it). */
public record AssetTypeRequest(
    @NotBlank @Size(max = 100) String name,
    @NotNull @Pattern(regexp = "^[A-Z0-9]{2,6}$") String codePrefix,
    Boolean active) {}
