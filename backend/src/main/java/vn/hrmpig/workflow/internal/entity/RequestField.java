package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One field of a request type (row of {@code wf_request_field}). */
@Embeddable
public class RequestField {

  @Column(name = "field_id", nullable = false)
  private UUID fieldId;

  @Column(name = "label", nullable = false)
  private String label;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false)
  private FieldType type;

  @Column(name = "required", nullable = false)
  private boolean required;

  @JdbcTypeCode(SqlTypes.ARRAY)
  @Column(name = "options", nullable = false)
  private String[] options;

  @Column(name = "system_key")
  private String systemKey;

  /** For JPA only. */
  protected RequestField() {}

  /**
   * Creates the field.
   *
   * @param fieldId stable id
   * @param label label shown to the submitter
   * @param type kind of value
   * @param required must be filled in
   * @param options choices of a {@link FieldType#SELECT}, else empty
   * @param systemKey key other modules read it by, or {@code null} for an HR field
   */
  public RequestField(
      UUID fieldId,
      String label,
      FieldType type,
      boolean required,
      List<String> options,
      String systemKey) {
    this.fieldId = fieldId;
    this.label = label;
    this.type = type;
    this.required = required;
    this.options = options.toArray(String[]::new);
    this.systemKey = systemKey;
  }

  public UUID getFieldId() {
    return fieldId;
  }

  public String getLabel() {
    return label;
  }

  public FieldType getType() {
    return type;
  }

  public boolean isRequired() {
    return required;
  }

  public List<String> getOptions() {
    return List.of(options);
  }

  public String getSystemKey() {
    return systemKey;
  }

  /** A template field that other modules read: HR cannot remove or change it. */
  public boolean isSystem() {
    return systemKey != null;
  }
}
