package vn.hrmpig.identity.internal.dto;

import java.util.UUID;
import vn.hrmpig.identity.internal.entity.AccountStatus;

/**
 * An account and its role in one company (TASK-057: at most one role per company).
 *
 * @param id account id
 * @param email login e-mail
 * @param status PENDING (invited), ACTIVE or DISABLED (locked)
 * @param systemAdmin the system administrator
 * @param role the role in the company asked for, {@code null} when it has none there
 */
public record CompanyAccountResponse(
    UUID id, String email, AccountStatus status, boolean systemAdmin, AssignmentResponse role) {}
