package vn.hrmpig.identity.internal.dto;

import java.time.LocalDate;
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
 * @param disabledReason LEFT when locked because the employee left, else null (TASK-023)
 * @param deactivateAfter last day of use when the employee is leaving, else null
 */
public record CompanyAccountResponse(
    UUID id,
    String email,
    AccountStatus status,
    boolean systemAdmin,
    AssignmentResponse role,
    String disabledReason,
    LocalDate deactivateAfter) {}
