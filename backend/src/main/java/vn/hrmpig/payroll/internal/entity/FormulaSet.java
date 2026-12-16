package vn.hrmpig.payroll.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * Immutable version of a company's payroll formula set stored as JSON AST items (BR-26, ADR-0007).
 */
@Entity
@Table(name = "pay_formula_set")
public class FormulaSet extends CompanyScopedEntity {

  @Column(name = "version_number", nullable = false, updatable = false)
  private int versionNumber;

  @Column(name = "active", nullable = false)
  private boolean active;

  @Column(name = "schema_version", nullable = false, updatable = false)
  private int schemaVersion = 1;

  @Column(name = "note", length = 500)
  private String note;

  @Column(name = "created_by_name", length = 200)
  private String createdByName;

  @ColumnTransformer(write = "?::jsonb")
  @Column(name = "items", nullable = false, columnDefinition = "jsonb")
  private String itemsJson;

  /** Required by JPA. */
  protected FormulaSet() {}

  /** Creates a new active formula set version. */
  public FormulaSet(
      UUID groupId,
      UUID companyId,
      int versionNumber,
      String note,
      String createdByName,
      String itemsJson) {
    super(groupId, companyId);
    this.versionNumber = versionNumber;
    this.active = true;
    this.schemaVersion = 1;
    this.note = note;
    this.createdByName = createdByName;
    this.itemsJson = itemsJson;
  }

  /** Marks this version as inactive when superseded by a newer version. */
  public void deactivate() {
    this.active = false;
  }

  public int getVersionNumber() {
    return versionNumber;
  }

  public boolean isActive() {
    return active;
  }

  public int getSchemaVersion() {
    return schemaVersion;
  }

  public String getNote() {
    return note;
  }

  public String getCreatedByName() {
    return createdByName;
  }

  public String getItemsJson() {
    return itemsJson;
  }
}
