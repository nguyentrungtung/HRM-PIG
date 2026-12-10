package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityPermissions;

/**
 * One granted action on one feature (row of {@code iam_role_permission}).
 *
 * @param feature the function group
 * @param action the action
 */
@Embeddable
public record RolePermission(
    @Enumerated(EnumType.STRING) @Column(name = "feature", nullable = false, length = 30)
        Feature feature,
    @Enumerated(EnumType.STRING) @Column(name = "action", nullable = false, length = 10)
        Action action) {

  /** The Spring Security authority, e.g. {@code EMPLOYEES:VIEW}. */
  public String authority() {
    return IdentityPermissions.authority(feature, action);
  }
}
