package vn.hrmpig.identity.internal.service;

import java.util.UUID;

/**
 * An invitation to send (outbox, ADR-0005). It carries the raw token because the e-mail needs it;
 * the publication record is deleted once the e-mail is sent ({@code completion-mode: delete}).
 *
 * @param accountId the invited account
 * @param email where to send the link
 * @param token raw one-time token (only its hash is stored elsewhere)
 */
public record AccountInvited(UUID accountId, String email, String token) {}
