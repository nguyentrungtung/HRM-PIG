package vn.hrmpig.document.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Configurable employee document type per company (LOAI_GIAY_TO, BR-22, BR-23). */
@Entity
@Table(name = "doc_type")
public class DocumentType extends CompanyScopedEntity {

  @Column(name = "code", nullable = false, length = 64)
  private String code;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  @Column(name = "sensitive", nullable = false)
  private boolean sensitive;

  @Column(name = "requires_expiry", nullable = false)
  private boolean requiresExpiry;

  @Column(name = "mandatory", nullable = false)
  private boolean mandatory;

  @Column(name = "active", nullable = false)
  private boolean active = true;

  /** JPA constructor. */
  protected DocumentType() {}

  /** Creates a new document type for a company. */
  public DocumentType(
      UUID groupId,
      UUID companyId,
      String code,
      String name,
      boolean sensitive,
      boolean requiresExpiry) {
    this(groupId, companyId, code, name, sensitive, requiresExpiry, false);
  }

  /** Creates a new document type for a company with explicit mandatory retention flag. */
  @SuppressWarnings("PMD.ExcessiveParameterList")
  public DocumentType(
      UUID groupId,
      UUID companyId,
      String code,
      String name,
      boolean sensitive,
      boolean requiresExpiry,
      boolean mandatory) {
    super(groupId, companyId);
    this.code = code;
    this.name = name;
    this.sensitive = sensitive;
    this.requiresExpiry = requiresExpiry;
    this.mandatory = mandatory;
    this.active = true;
  }

  public String getCode() {
    return code;
  }

  public String getName() {
    return name;
  }

  public void setName(String name) {
    this.name = name;
  }

  public boolean isSensitive() {
    return sensitive;
  }

  public void setSensitive(boolean sensitive) {
    this.sensitive = sensitive;
  }

  public boolean isRequiresExpiry() {
    return requiresExpiry;
  }

  public void setRequiresExpiry(boolean requiresExpiry) {
    this.requiresExpiry = requiresExpiry;
  }

  public boolean isMandatory() {
    return mandatory;
  }

  public void setMandatory(boolean mandatory) {
    this.mandatory = mandatory;
  }

  public boolean isActive() {
    return active;
  }

  public void setActive(boolean active) {
    this.active = active;
  }
}
