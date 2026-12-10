package vn.hrmpig.identity.internal.service;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import vn.hrmpig.identity.DataScope;

/**
 * What an account may do and see right now, recomputed after any role / assignment / status change
 * (cached in {@code role-permissions}).
 *
 * @param accountId the account
 * @param active the account may use the system; false logs it out on its next request (US-09 AC2)
 * @param systemAdmin sees and manages the whole group
 * @param authorities {@code FEATURE:ACTION} union of the roles, plus {@code SENSITIVE:VIEW}
 * @param scope data scope, union of the assignments
 */
public record AccountAccess(
    UUID accountId, boolean active, boolean systemAdmin, Set<String> authorities, DataScope scope) {

  /** Copies the authorities so the access cannot change after it is built. */
  public AccountAccess {
    authorities = new HashSet<>(authorities);
  }

  /** An account that may not use the system any more. */
  public static AccountAccess inactive(UUID accountId) {
    return new AccountAccess(accountId, false, false, Set.of(), DataScope.none());
  }
}
