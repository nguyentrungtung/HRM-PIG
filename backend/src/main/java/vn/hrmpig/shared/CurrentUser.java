package vn.hrmpig.shared;

import java.util.UUID;

/**
 * The logged-in user as other modules see it; the security principal implements it, so shared code
 * (auditing, logging) needs no dependency on {@code identity}.
 */
public interface CurrentUser {

  /** Account id. */
  UUID id();

  /** Login e-mail. */
  String email();
}
