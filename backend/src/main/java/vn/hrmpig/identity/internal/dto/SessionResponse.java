package vn.hrmpig.identity.internal.dto;

import java.time.Instant;

/**
 * One open session of the signed-in account (US-49, BR-40).
 *
 * @param handle stand-in for the session (SHA-256 of its id, 32 hex characters); never the id
 * @param browser browser name, e.g. Chrome
 * @param os operating system, e.g. Windows
 * @param ip address the session signed in from
 * @param createdAt when it signed in
 * @param lastAccessedAt last request
 * @param current true for the session making this request
 */
public record SessionResponse(
    String handle,
    String browser,
    String os,
    String ip,
    Instant createdAt,
    Instant lastAccessedAt,
    boolean current) {}
