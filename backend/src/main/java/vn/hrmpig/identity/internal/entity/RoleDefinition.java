package vn.hrmpig.identity.internal.entity;

import java.util.Set;

/**
 * What a role grants.
 *
 * @param name display name, unique in the company
 * @param scope data scope
 * @param viewSensitive may see sensitive fields (BR-03)
 * @param permissions granted actions
 */
public record RoleDefinition(
    String name, RoleScope scope, boolean viewSensitive, Set<RolePermission> permissions) {

  /** Copies the permissions so the definition is immutable. */
  public RoleDefinition {
    permissions = Set.copyOf(permissions);
  }
}
