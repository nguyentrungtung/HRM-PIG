package vn.hrmpig.identity.internal.service;

import java.util.UUID;

/**
 * An invitation to send (outbox, ADR-0005). It names the account only: the listener creates the
 * one-time token when it sends, so no raw token is ever stored (ADR-0013), not even in the outbox.
 *
 * @param accountId the invited account
 */
public record AccountInvited(UUID accountId) {}
