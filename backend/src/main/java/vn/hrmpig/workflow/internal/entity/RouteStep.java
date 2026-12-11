package vn.hrmpig.workflow.internal.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.util.UUID;

/** One step of a route (row of {@code wf_route_step}); the condition is optional (BR-10). */
@Embeddable
public class RouteStep {

  @Enumerated(EnumType.STRING)
  @Column(name = "approver_kind", nullable = false)
  private ApproverKind approverKind;

  @Column(name = "approver_employee_id")
  private UUID approverEmployeeId;

  @Column(name = "condition_field_id")
  private UUID conditionFieldId;

  @Enumerated(EnumType.STRING)
  @Column(name = "condition_operator")
  private ConditionOperator conditionOperator;

  @Column(name = "condition_value")
  private String conditionValue;

  /** For JPA only. */
  protected RouteStep() {}

  /**
   * Creates the step.
   *
   * @param approverKind who approves
   * @param approverEmployeeId the employee of {@link ApproverKind#EMPLOYEE}, else {@code null}
   * @param conditionFieldId field the condition reads, or {@code null} for none
   * @param conditionOperator comparison, or {@code null}
   * @param conditionValue value compared with, or {@code null}
   */
  public RouteStep(
      ApproverKind approverKind,
      UUID approverEmployeeId,
      UUID conditionFieldId,
      ConditionOperator conditionOperator,
      String conditionValue) {
    this.approverKind = approverKind;
    this.approverEmployeeId = approverEmployeeId;
    this.conditionFieldId = conditionFieldId;
    this.conditionOperator = conditionOperator;
    this.conditionValue = conditionValue;
  }

  /** A step without condition. */
  public static RouteStep always(ApproverKind kind) {
    return new RouteStep(kind, null, null, null, null);
  }

  public ApproverKind getApproverKind() {
    return approverKind;
  }

  public UUID getApproverEmployeeId() {
    return approverEmployeeId;
  }

  public UUID getConditionFieldId() {
    return conditionFieldId;
  }

  public ConditionOperator getConditionOperator() {
    return conditionOperator;
  }

  public String getConditionValue() {
    return conditionValue;
  }

  /** Whether the step only applies when its condition holds. */
  public boolean hasCondition() {
    return conditionFieldId != null;
  }
}
