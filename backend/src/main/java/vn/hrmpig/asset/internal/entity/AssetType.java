package vn.hrmpig.asset.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Kind of asset with the prefix of its generated codes (LOAI_TAI_SAN, BR-31). */
@Entity
@Table(name = "ast_asset_type")
public class AssetType extends CompanyScopedEntity {

  @Column(name = "name", nullable = false, length = 100)
  private String name;

  @Column(name = "code_prefix", nullable = false, length = 6)
  private String codePrefix;

  @Column(name = "next_seq", nullable = false)
  private int nextSeq = 1;

  @Column(name = "active", nullable = false)
  private boolean active = true;

  /** JPA constructor. */
  protected AssetType() {}

  /** Creates a type of {@code companyId}. */
  public AssetType(UUID groupId, UUID companyId, String name, String codePrefix) {
    super(groupId, companyId);
    this.name = name;
    this.codePrefix = codePrefix;
  }

  /**
   * Takes the next number of the generated code sequence.
   *
   * @return the number to try
   */
  public int takeNextSeq() {
    return nextSeq++;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public String getCodePrefix() {
    return codePrefix;
  }

  public void setCodePrefix(String codePrefix) {
    this.codePrefix = codePrefix;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
