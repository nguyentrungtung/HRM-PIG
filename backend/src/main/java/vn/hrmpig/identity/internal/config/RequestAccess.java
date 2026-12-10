package vn.hrmpig.identity.internal.config;

import jakarta.servlet.http.HttpServletRequest;

/** Refreshes the caller's access for one request; implemented by the service layer. */
public interface RequestAccess {

  /**
   * Replaces the request's authentication with the account's current authorities and scope, or ends
   * the session of an account that may not use the system any more.
   */
  void refresh(HttpServletRequest request);
}
