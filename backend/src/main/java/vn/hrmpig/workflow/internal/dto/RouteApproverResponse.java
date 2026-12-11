package vn.hrmpig.workflow.internal.dto;

import java.util.UUID;

/**
 * One approver of a previewed step.
 *
 * @param accountId login account
 * @param employeeId employee record, or {@code null}
 * @param name full name, or {@code null}
 */
public record RouteApproverResponse(UUID accountId, UUID employeeId, String name) {}
