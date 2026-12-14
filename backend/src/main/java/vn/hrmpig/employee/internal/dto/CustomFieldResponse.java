package vn.hrmpig.employee.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.employee.internal.entity.CustomFieldType;

/**
 * An active custom field of a company.
 *
 * @param id field id, the key of its value in {@code customValues}
 * @param companyId company
 * @param name label on the form
 * @param type kind of value
 * @param options choices of a SELECT field
 * @param required whether a value is required on save
 * @param position order on the form
 * @param version for optimistic locking
 */
public record CustomFieldResponse(
    UUID id,
    UUID companyId,
    String name,
    CustomFieldType type,
    List<String> options,
    boolean required,
    int position,
    long version) {}
