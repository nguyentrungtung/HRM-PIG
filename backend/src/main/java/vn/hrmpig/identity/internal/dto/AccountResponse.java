package vn.hrmpig.identity.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.identity.internal.entity.AccountStatus;

/**
 * Deprecated in TASK-057 (sunset 2027-03-31): use {@link CompanyAccountResponse} on {@code
 * /api/v1/companies/{companyId}/accounts}.
 *
 * @param id account id
 * @param email login e-mail
 * @param status PENDING (invited), ACTIVE or DISABLED (locked)
 * @param systemAdmin the system administrator
 * @param assignments roles held in visible companies
 */
public record AccountResponse(
    UUID id,
    String email,
    AccountStatus status,
    boolean systemAdmin,
    List<AssignmentResponse> assignments) {}
