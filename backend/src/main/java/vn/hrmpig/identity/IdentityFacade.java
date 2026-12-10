package vn.hrmpig.identity;

import java.util.Optional;
import java.util.UUID;

/** What other modules may ask the identity module. */
public interface IdentityFacade {

  /**
   * The account with this login e-mail, compared without case (e-mails are unique system-wide).
   *
   * @param email the e-mail
   * @return the account id, or empty
   */
  Optional<UUID> accountIdByEmail(String email);
}
