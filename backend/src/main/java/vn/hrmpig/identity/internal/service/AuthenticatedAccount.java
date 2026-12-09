package vn.hrmpig.identity.internal.service;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;
import vn.hrmpig.shared.CurrentUser;

/**
 * Principal stored in the session after a successful login (no password, no entity).
 *
 * @param id account id
 * @param email login e-mail
 * @param groupId group of the installation, for the tenant context
 * @param systemAdmin sees and manages the whole group (TASK-013 Q3)
 */
public record AuthenticatedAccount(UUID id, String email, UUID groupId, boolean systemAdmin)
    implements CurrentUser, Serializable {
  @Serial private static final long serialVersionUID = 1L;
}
