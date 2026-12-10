package vn.hrmpig.identity.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.identity.internal.entity.AccountStatus;

/**
 * An account and its roles (only roles of companies the caller sees).
 *
 * @param id account id
 * @param email login e-mail
 * @param status PENDING (invited), ACTIVE or DISABLED (locked)
 * @param systemAdmin the system administrator
 * @param assignments roles held
 */
public record AccountResponse(
    UUID id,
    String email,
    AccountStatus status,
    boolean systemAdmin,
    List<AssignmentResponse> assignments) {}
