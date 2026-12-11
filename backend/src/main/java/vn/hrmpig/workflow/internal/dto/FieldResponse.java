package vn.hrmpig.workflow.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.FieldType;

/**
 * One field of a request type.
 *
 * @param id stable id
 * @param label label
 * @param type kind of value
 * @param required must be filled in
 * @param options choices of a select
 * @param system a template field other modules read: cannot be removed or changed
 */
public record FieldResponse(
    UUID id,
    String label,
    FieldType type,
    boolean required,
    List<String> options,
    boolean system) {}
