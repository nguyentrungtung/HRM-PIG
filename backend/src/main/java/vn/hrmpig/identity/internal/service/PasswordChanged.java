package vn.hrmpig.identity.internal.service;

import java.time.Instant;
import java.util.UUID;

/**
 * An account changed its password (BR-39, SEC-20): the owner gets a notification e-mail.
 *
 * @param accountId the account
 * @param at when the password was changed
 */
public record PasswordChanged(UUID accountId, Instant at) {}
