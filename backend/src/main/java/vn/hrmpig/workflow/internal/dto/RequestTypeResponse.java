package vn.hrmpig.workflow.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/**
 * A request type with its fields and route.
 *
 * @param id type id
 * @param companyId owning company
 * @param templateCode the BR-09 template, or {@code null} for a type HR defined
 * @param name name
 * @param description description, or {@code null}
 * @param status whether employees may send it
 * @param fields fields in order
 * @param steps route in order
 * @param monthlyQuota requests a month per employee before new ones are tagged, or {@code null}
 * @param version optimistic-lock version
 */
public record RequestTypeResponse(
    UUID id,
    UUID companyId,
    RequestTypeTemplate templateCode,
    String name,
    String description,
    RequestTypeStatus status,
    List<FieldResponse> fields,
    List<StepDto> steps,
    Integer monthlyQuota,
    long version) {}
