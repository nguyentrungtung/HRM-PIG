package vn.hrmpig.workflow.internal.dto;

import vn.hrmpig.workflow.internal.entity.RequestTypeStatus;

/**
 * Query of the request type list.
 *
 * @param status only types in this state, or {@code null} for all (configurers only)
 */
public record RequestTypeFilter(RequestTypeStatus status) {}
