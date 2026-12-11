package vn.hrmpig.workflow.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.FieldType;

/**
 * One field of a request type as HR sends it.
 *
 * @param id id of an existing field, or {@code null} for a new one
 * @param label label, unique in the type
 * @param type kind of value
 * @param required must be filled in
 * @param options 1 to 50 choices of a select; ignored for other types
 */
public record FieldRequest(
    UUID id,
    @NotBlank @Size(max = 100) String label,
    @NotNull FieldType type,
    boolean required,
    @Size(max = 50) List<@NotBlank @Size(max = 100) String> options) {

  /** The options are never null after binding. */
  public FieldRequest {
    options = options == null ? List.of() : List.copyOf(options);
  }
}
