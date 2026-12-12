package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.UUID;

/**
 * One field value of a request (row of {@code wf_request_value}); the label and kind are copied so
 * the request stays readable after HR changes the type.
 */
@Embeddable
public class RequestValue {

  @Column(name = "field_id", nullable = false)
  private UUID fieldId;

  @Column(name = "label", nullable = false)
  private String label;

  @Enumerated(EnumType.STRING)
  @Column(name = "type", nullable = false)
  private FieldType type;

  @Column(name = "value", nullable = false)
  private String value;

  /** For JPA only. */
  protected RequestValue() {}

  /** Creates the value of a field as it was when the request was sent. */
  public RequestValue(UUID fieldId, String label, FieldType type, String value) {
    this.fieldId = fieldId;
    this.label = label;
    this.type = type;
    this.value = value;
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

  public String getValue() {
    return value;
  }
}
