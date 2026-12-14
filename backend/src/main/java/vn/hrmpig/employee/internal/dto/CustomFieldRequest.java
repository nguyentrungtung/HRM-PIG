package vn.hrmpig.employee.internal.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.employee.internal.entity.CustomFieldType;

/**
 * Body to declare or change a custom field (US-03). The company and the type cannot change once the
 * field exists; options only for SELECT, where existing ones cannot be removed.
 *
 * @param companyId company that declares the field
 * @param name unique among the company's active fields, case-insensitive
 * @param type kind of value
 * @param options choices of a SELECT field (1 to 50); empty for other kinds
 * @param required whether every saved record must have a value
 * @param position order on the form, ascending
 * @param version version the editor saw (update only)
 */
public record CustomFieldRequest(
    @NotNull UUID companyId,
    @NotBlank @Size(max = 100) String name,
    @NotNull CustomFieldType type,
    @Size(max = 50) List<@NotBlank @Size(max = 100) String> options,
    boolean required,
    @Min(0) @Max(999) int position,
    @Min(0) Long version) {

  /** Options are never null, trimmed, in the order given. */
  public CustomFieldRequest {
    options = options == null ? List.of() : options.stream().map(String::strip).toList();
  }
}
