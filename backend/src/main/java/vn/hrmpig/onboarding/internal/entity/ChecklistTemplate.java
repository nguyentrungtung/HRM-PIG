package vn.hrmpig.onboarding.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/** Company checklist template for onboarding or offboarding (US-46, BR-37). */
@Entity
@Table(name = "onb_template")
public class ChecklistTemplate extends CompanyScopedEntity {

  @Enumerated(EnumType.STRING)
  @Column(name = "kind", nullable = false, length = 12, updatable = false)
  private ChecklistKind kind;

  @Column(name = "name", nullable = false, length = 100)
  private String name;

  @Column(name = "description", length = 500)
  private String description;

  @Column(name = "active", nullable = false)
  private boolean active = true;

  @Column(name = "is_default", nullable = false)
  private boolean isDefault;

  @Column(name = "asset_return_role_id")
  private UUID assetReturnRoleId;

  @ColumnTransformer(write = "?::jsonb")
  @Convert(converter = TemplateItemsConverter.class)
  @Column(name = "items", nullable = false, columnDefinition = "jsonb")
  private List<TemplateItemSpec> items = List.of();

  /** For JPA only. */
  protected ChecklistTemplate() {}

  /** Creates a template for {@code kind} inside {@code companyId}. */
  public ChecklistTemplate(UUID groupId, UUID companyId, ChecklistKind kind) {
    super(groupId, companyId);
    this.kind = kind;
  }

  /** Replaces mutable template properties. */
  public void apply(
      String name,
      String description,
      boolean active,
      boolean isDefault,
      UUID assetReturnRoleId,
      List<TemplateItemSpec> items) {
    this.name = name;
    this.description = description;
    this.active = active;
    this.isDefault = active && isDefault;
    this.assetReturnRoleId = this.kind == ChecklistKind.OFFBOARDING ? assetReturnRoleId : null;
    this.items = List.copyOf(items);
  }

  /** Clears the default flag when another template becomes default for the same kind. */
  public void clearDefault() {
    this.isDefault = false;
  }

  public ChecklistKind getKind() {
    return kind;
  }

  public String getName() {
    return name;
  }

  public String getDescription() {
    return description;
  }

  public boolean isActive() {
    return active;
  }

  public boolean isDefault() {
    return isDefault;
  }

  public UUID getAssetReturnRoleId() {
    return assetReturnRoleId;
  }

  public List<TemplateItemSpec> getItems() {
    return List.copyOf(items);
  }
}
