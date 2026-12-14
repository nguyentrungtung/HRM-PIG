package vn.hrmpig.employee.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.List;
import java.util.UUID;
import vn.hrmpig.shared.tenant.CompanyScopedEntity;

/**
 * A field a company adds to its employee records (US-03, BR-07). The type never changes once
 * created; hiding keeps the values already stored (TASK-018 Q4).
 */
@Entity
@Table(name = "emp_custom_field")
public class CustomField extends CompanyScopedEntity {

  @Column(nullable = false, length = 100)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 10, updatable = false)
  private CustomFieldType type;

  @Convert(converter = JsonText.StringList.class)
  @Column(nullable = false)
  private List<String> options = List.of();

  @Column(nullable = false)
  private boolean required;

  @Column(nullable = false)
  private int position;

  @Column(nullable = false)
  private boolean active = true;

  /** For JPA only. */
  protected CustomField() {}

  /**
   * A new active field.
   *
   * @param groupId group
   * @param companyId company that declares it
   * @param type kind, fixed for good
   */
  public CustomField(UUID groupId, UUID companyId, CustomFieldType type) {
    super(groupId, companyId);
    this.type = type;
  }

  /** Sets what may change: name, options, required flag and position. */
  public void define(String name, List<String> options, boolean required, int position) {
    this.name = name;
    this.options = List.copyOf(options);
    this.required = required;
    this.position = position;
  }

  /** Hides the field: no longer shown nor checked; stored values stay. */
  public void hide() {
    this.active = false;
  }

  public String getName() {
    return name;
  }

  public CustomFieldType getType() {
    return type;
  }

  public List<String> getOptions() {
    return options;
  }

  public boolean isRequired() {
    return required;
  }

  public int getPosition() {
    return position;
  }

  public boolean isActive() {
    return active;
  }
}
