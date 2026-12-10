package vn.hrmpig.employee.internal.service;

import java.util.UUID;

/**
 * A record was saved without an account link; try again once it is committed (an account created at
 * the same moment may not have seen it).
 *
 * @param employeeId the record
 */
public record LinkPending(UUID employeeId) {}
