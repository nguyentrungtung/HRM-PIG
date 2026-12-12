package vn.hrmpig.workflow.internal.dto;

import vn.hrmpig.workflow.internal.entity.RequestStatus;

/**
 * Query of the "my requests" list.
 *
 * @param status only requests in this state, or {@code null} for all
 */
public record RequestFilter(RequestStatus status) {}
