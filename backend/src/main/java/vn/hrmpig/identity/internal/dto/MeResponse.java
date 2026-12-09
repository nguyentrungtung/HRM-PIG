package vn.hrmpig.identity.internal.dto;

import java.util.UUID;

/**
 * Body of {@code GET /api/v1/auth/me}.
 *
 * @param id account id
 * @param email login e-mail
 * @param systemAdmin may manage the organization (shows the menu)
 */
public record MeResponse(UUID id, String email, boolean systemAdmin) {}
