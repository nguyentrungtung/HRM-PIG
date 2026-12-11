package vn.hrmpig.workflow.internal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeProfile;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.workflow.internal.dto.ConditionDto;
import vn.hrmpig.workflow.internal.dto.FieldRequest;
import vn.hrmpig.workflow.internal.dto.StepDto;
import vn.hrmpig.workflow.internal.entity.ApproverKind;
import vn.hrmpig.workflow.internal.entity.FieldType;
import vn.hrmpig.workflow.internal.entity.RequestField;
import vn.hrmpig.workflow.internal.entity.RouteStep;

/**
 * Checks fields and steps HR sends and turns them into the stored form (BR-09, BR-10, AC12, AC13).
 */
@Component
class RequestTypeRules {

  private final EmployeeFacade employees;

  RequestTypeRules(EmployeeFacade employees) {
    this.employees = employees;
  }

  /**
   * The new fields: existing ones keep their id (and system key), new ones get an id. System fields
   * must all stay, unchanged.
   */
  List<RequestField> fields(List<FieldRequest> incoming, List<RequestField> existing) {
    Map<UUID, RequestField> known = new HashMap<>();
    existing.forEach(f -> known.put(f.getFieldId(), f));
    Set<String> labels = new HashSet<>();
    Set<UUID> kept = new HashSet<>();
    List<RequestField> fields = new ArrayList<>();
    for (int i = 0; i < incoming.size(); i++) {
      RequestField field = field(i, incoming.get(i), known, kept);
      if (!labels.add(field.getLabel().toLowerCase(Locale.ROOT))) {
        throw invalidField(i, "Two fields have the label " + field.getLabel());
      }
      fields.add(field);
    }
    existing.stream()
        .filter(RequestField::isSystem)
        .filter(before -> !kept.contains(before.getFieldId()))
        .findFirst()
        .ifPresent(before -> {
          throw locked(before);
        });
    return fields;
  }

  /** One field: an existing one (id in {@code known}, added to {@code kept}) or a new one. */
  private static RequestField field(
      int index, FieldRequest field, Map<UUID, RequestField> known, Set<UUID> kept) {
    List<String> options = options(index, field);
    if (field.id() == null) {
      return new RequestField(
          UUID.randomUUID(), field.label().strip(), field.type(), field.required(), options, null);
    }
    RequestField before = known.get(field.id());
    if (before == null || !kept.add(field.id())) {
      throw invalidField(index, "Unknown field id");
    }
    RequestField after =
        new RequestField(
            before.getFieldId(),
            field.label().strip(),
            field.type(),
            field.required(),
            options,
            before.getSystemKey());
    if (before.isSystem() && !sameDefinition(before, after)) {
      throw locked(before);
    }
    return after;
  }

  /** The new route of a type of {@code companyId} with these fields. */
  List<RouteStep> steps(UUID companyId, List<StepDto> incoming, List<RequestField> fields) {
    List<RouteStep> steps = new ArrayList<>();
    for (int i = 0; i < incoming.size(); i++) {
      StepDto step = incoming.get(i);
      checkApprover(companyId, i, step);
      ConditionDto condition = step.condition();
      if (condition == null) {
        steps.add(new RouteStep(step.approverKind(), step.approverEmployeeId(), null, null, null));
        continue;
      }
      String value = condition.value().strip();
      checkCondition(i, condition, value, fields);
      steps.add(
          new RouteStep(
              step.approverKind(),
              step.approverEmployeeId(),
              condition.fieldId(),
              condition.operator(),
              value));
    }
    return steps;
  }

  private void checkApprover(UUID companyId, int index, StepDto step) {
    if (step.approverKind() != ApproverKind.EMPLOYEE) {
      if (step.approverEmployeeId() != null) {
        throw invalidStep(index, "Only an EMPLOYEE step names an employee");
      }
      return;
    }
    boolean working =
        step.approverEmployeeId() != null
            && employees
                .profile(step.approverEmployeeId())
                .filter(p -> p.companyId().equals(companyId))
                .filter(EmployeeProfile::working)
                .isPresent();
    if (!working) {
      throw invalidStep(index, "The approver must be a working employee of the company");
    }
  }

  private static void checkCondition(
      int index, ConditionDto condition, String value, List<RequestField> fields) {
    RequestField field =
        fields.stream()
            .filter(f -> f.getFieldId().equals(condition.fieldId()))
            .findFirst()
            .orElseThrow(() -> invalidCondition(index, "The condition reads an unknown field"));
    boolean valid =
        switch (field.getType()) {
          case NUMBER -> isNumber(value);
          case SELECT -> !condition.operator().ordering() && field.getOptions().contains(value);
          default -> false;
        };
    if (!valid) {
      throw invalidCondition(
          index, "Conditions compare a number field with a number, or a choice with = / ≠");
    }
  }

  private static List<String> options(int index, FieldRequest field) {
    if (field.type() != FieldType.SELECT) {
      return List.of();
    }
    List<String> options = field.options().stream().map(String::strip).distinct().toList();
    if (options.isEmpty()) {
      throw invalidField(index, "A select needs at least one option");
    }
    return options;
  }

  private static boolean sameDefinition(RequestField a, RequestField b) {
    return a.getLabel().equals(b.getLabel())
        && a.getType() == b.getType()
        && a.isRequired() == b.isRequired()
        && Objects.equals(a.getOptions(), b.getOptions());
  }

  /** Whether {@code value} is a decimal number such as {@code 3} or {@code 0.5}. */
  static boolean isNumber(String value) {
    try {
      new BigDecimal(value);
      return true;
    } catch (NumberFormatException e) {
      return false;
    }
  }

  private static BusinessException locked(RequestField field) {
    return new BusinessException(
        WorkflowErrorCode.SYSTEM_FIELD_LOCKED,
        "System field " + field.getLabel() + " cannot be removed or changed",
        Map.of("field", field.getLabel()));
  }

  private static BusinessException invalidField(int index, String detail) {
    return new BusinessException(
        WorkflowErrorCode.INVALID_FIELD, detail, Map.of("field", index + 1));
  }

  private static BusinessException invalidStep(int index, String detail) {
    return new BusinessException(WorkflowErrorCode.INVALID_STEP, detail, Map.of("step", index + 1));
  }

  private static BusinessException invalidCondition(int index, String detail) {
    return new BusinessException(
        WorkflowErrorCode.INVALID_CONDITION, detail, Map.of("step", index + 1));
  }
}
