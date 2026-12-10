package vn.hrmpig.identity;

import java.util.Optional;

/** The access of the account behind the current request (TASK-017). */
public interface CurrentAccess {

  /**
   * The caller's access.
   *
   * @return empty outside an authenticated request
   */
  Optional<CallerAccess> get();
}
