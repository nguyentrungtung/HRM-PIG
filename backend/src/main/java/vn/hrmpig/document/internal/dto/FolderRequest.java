package vn.hrmpig.document.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;

/** Request payload to create or update a company document folder. */
public record FolderRequest(
    UUID companyId, UUID parentId, @NotBlank @Size(max = 120) String name) {}
