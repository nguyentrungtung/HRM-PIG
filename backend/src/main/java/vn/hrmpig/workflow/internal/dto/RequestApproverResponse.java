package vn.hrmpig.workflow.internal.dto;

import java.util.UUID;

/** One approver assigned to a step of a sent request. */
public record RequestApproverResponse(
    UUID accountId,
    UUID employeeId,
    String name,
    UUID delegatedFromAccountId,
    String delegatedFromName) {}
