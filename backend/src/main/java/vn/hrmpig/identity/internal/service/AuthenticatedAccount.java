package vn.hrmpig.identity.internal.service;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;
import vn.hrmpig.shared.CurrentUser;

/** Principal stored in the session after a successful login (no password, no entity). */
public record AuthenticatedAccount(UUID id, String email) implements CurrentUser, Serializable {
  @Serial private static final long serialVersionUID = 1L;
}
