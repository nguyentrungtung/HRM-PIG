package vn.hrmpig.identity.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** A role given to an account (GAN_VAI_TRO); {@code unitId} roots a UNIT-scoped role. */
@Entity
@Table(name = "iam_role_assignment")
public class RoleAssignment extends CompanyScopedEntity {

  @Column(name = "account_id", nullable = false, updatable = false)
  private UUID accountId;

  @Column(name = "role_id", nullable = false, updatable = false)
  private UUID roleId;

  @Column(name = "unit_id", updatable = false)
  private UUID unitId;

  /** For JPA only. */
  protected RoleAssignment() {}

  /** Gives {@code roleId} (a role of {@code companyId}) to {@code accountId}. */
  public RoleAssignment(UUID groupId, UUID companyId, UUID accountId, UUID roleId, UUID unitId) {
    super(groupId, companyId);
    this.accountId = accountId;
    this.roleId = roleId;
    this.unitId = unitId;
  }

  public UUID getAccountId() {
    return accountId;
  }

  public UUID getRoleId() {
    return roleId;
  }

  public UUID getUnitId() {
    return unitId;
  }
}
