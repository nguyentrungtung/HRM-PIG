package vn.hrmpig.identity.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.identity.DataScope;

/**
 * Body of {@code GET /api/v1/auth/me}.
 *
 * @param id account id
 * @param email login e-mail
 * @param systemAdmin may manage the organization (shows the menu)
 * @param permissions {@code FEATURE:ACTION} authorities of the caller's roles, sorted (menus)
 * @param scope data scope of the caller's roles (TASK-015)
 */
public record MeResponse(
    UUID id, String email, boolean systemAdmin, List<String> permissions, DataScope scope) {}
