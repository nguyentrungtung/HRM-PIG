package vn.hrmpig.organization.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * A unit of the company tree (DON_VI). {@code unit_path} is computed by the database on insert and
 * rewritten for the whole subtree on a move.
 */
@Entity
@Table(name = "org_unit")
public class Unit extends CompanyScopedEntity {

  @Column(name = "parent_id")
  private UUID parentId;

  @Column(name = "code", nullable = false, length = 20)
  private String code;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false, length = 20)
  private UnitType type;

  @Column(name = "unit_path", insertable = false, updatable = false)
  private String unitPath;

  @Column(name = "head_employee_id")
  private UUID headEmployeeId;

  /** For JPA only. */
  protected Unit() {}

  /** Creates a unit under {@code parentId} ({@code null} = top level). */
  public Unit(
      UUID groupId, UUID companyId, UUID parentId, String code, String name, UnitType type) {
    super(groupId, companyId);
    this.parentId = parentId;
    rename(code, name, type);
  }

  /** Changes code, name and type. */
  public final void rename(String code, String name, UnitType type) {
    this.code = code;
    this.name = name;
    this.type = type;
  }

  /** Sets the head of the unit, {@code null} = none (TASK-026). */
  public void appointHead(UUID employeeId) {
    this.headEmployeeId = employeeId;
  }

  /** Re-parents the unit; the caller rewrites the subtree paths. */
  public void moveTo(UUID newParentId) {
    this.parentId = newParentId;
  }

  public UUID getParentId() {
    return parentId;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public UnitType getType() {
    return type;
  }

  public String getUnitPath() {
    return unitPath;
  }

  public UUID getHeadEmployeeId() {
    return headEmployeeId;
  }
}
