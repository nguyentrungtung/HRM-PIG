package vn.hrmpig.workflow.internal.dto;

import java.util.UUID;
import vn.hrmpig.workflow.internal.entity.FieldType;

/** One field value frozen on a sent request. */
public record RequestValueResponse(UUID fieldId, String label, FieldType type, String value) {}
