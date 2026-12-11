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
 * @param permissions deprecated union of authorities across companies (sunset 2027-03-31)
 * @param companies the companies where the caller holds a role, with the rights there: menus and
 *     buttons follow the working company (TASK-057)
 * @param scope data scope of the caller's roles (TASK-015)
 */
public record MeResponse(
    UUID id,
    String email,
    boolean systemAdmin,
    List<String> permissions,
    List<CompanyPermissionsDto> companies,
    DataScope scope) {}
