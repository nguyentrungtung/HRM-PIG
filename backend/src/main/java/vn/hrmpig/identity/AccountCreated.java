package vn.hrmpig.identity;

import java.util.UUID;

/**
 * An account was created (US-09); published in the creating transaction. The employee module links
 * the account to the record with the same e-mail (TASK-017 AC8).
 *
 * @param accountId the new account
 * @param email its login e-mail
 */
public record AccountCreated(UUID accountId, String email) {}
