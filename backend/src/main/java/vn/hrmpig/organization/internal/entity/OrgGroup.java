package vn.hrmpig.organization.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import vn.hrmpig.shared.BaseEntity;

/** The group (TAP_DOAN) owning every company of the installation. */
@Entity
@Table(name = "org_group")
public class OrgGroup extends BaseEntity {

  @Column(name = "code", nullable = false, length = 20)
  private String code;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  /** For JPA only. */
  protected OrgGroup() {}

  /** Creates a group. */
  public OrgGroup(String code, String name) {
    this.code = code;
    this.name = name;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }
}
