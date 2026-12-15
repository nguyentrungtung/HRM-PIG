package vn.hrmpig.identity.internal.service;

import java.time.Instant;
import java.util.UUID;

/**
 * An account signed in from a browser it never used before (BR-40): the owner gets an alert.
 *
 * @param accountId the account
 * @param at when it signed in
 * @param ip address it signed in from
 * @param userAgent the browser's User-Agent
 */
public record NewDeviceLogin(UUID accountId, Instant at, String ip, String userAgent) {}
