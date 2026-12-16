package vn.hrmpig.workflow.internal.dto;

import java.util.UUID;

/**
 * One approver of a previewed step.
 *
 * @param accountId login account
 * @param employeeId employee record, or {@code null}
 * @param name full name, or {@code null}
 * @param delegatedFromAccountId original approver account when delegated, or {@code null}
 * @param delegatedFromName original approver full name when delegated, or {@code null}
 */
public record RouteApproverResponse(
    UUID accountId,
    UUID employeeId,
    String name,
    UUID delegatedFromAccountId,
    String delegatedFromName) {}
