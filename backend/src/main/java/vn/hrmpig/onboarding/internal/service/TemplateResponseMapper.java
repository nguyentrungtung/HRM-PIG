package vn.hrmpig.onboarding.internal.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.internal.dto.TemplateItemResponse;
import vn.hrmpig.onboarding.internal.dto.TemplateResponse;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistTemplate;
import vn.hrmpig.onboarding.internal.entity.TemplateItemSpec;

/** Maps {@link ChecklistTemplate} entities to API responses with batch name resolution. */
@Component
class TemplateResponseMapper {

  private final IdentityFacade identity;
  private final EmployeeFacade employees;

  TemplateResponseMapper(IdentityFacade identity, EmployeeFacade employees) {
    this.identity = identity;
    this.employees = employees;
  }

  List<TemplateResponse> mapAll(List<ChecklistTemplate> rows) {
    if (rows.isEmpty()) {
      return List.of();
    }
    Set<UUID> roleIds = new HashSet<>();
    Set<UUID> employeeIds = new HashSet<>();
    for (ChecklistTemplate t : rows) {
      if (t.getAssetReturnRoleId() != null) {
        roleIds.add(t.getAssetReturnRoleId());
      }
      for (TemplateItemSpec item : t.getItems()) {
        if (item.assigneeRoleId() != null) {
          roleIds.add(item.assigneeRoleId());
        }
        if (item.assigneeEmployeeId() != null) {
          employeeIds.add(item.assigneeEmployeeId());
        }
      }
    }
    Map<UUID, String> roleNames = identity.roleNamesByIds(roleIds);
    Map<UUID, EmployeeLabel> empLabels = employees.employeeLabels(employeeIds);
    return rows.stream().map(t -> mapTemplate(t, roleNames, empLabels)).toList();
  }

  private static TemplateResponse mapTemplate(
      ChecklistTemplate t, Map<UUID, String> roleNames, Map<UUID, EmployeeLabel> empLabels) {
    List<TemplateItemResponse> items =
        t.getItems().stream().map(i -> mapItem(i, roleNames, empLabels)).toList();
    String assetRoleName =
        t.getAssetReturnRoleId() == null ? null : roleNames.get(t.getAssetReturnRoleId());
    return new TemplateResponse(
        t.getId(),
        t.getCompanyId(),
        t.getKind(),
        t.getName(),
        t.getDescription(),
        t.isActive(),
        t.isDefault(),
        t.getAssetReturnRoleId(),
        assetRoleName,
        items,
        t.getVersion());
  }

  private static TemplateItemResponse mapItem(
      TemplateItemSpec item, Map<UUID, String> roleNames, Map<UUID, EmployeeLabel> empLabels) {
    String assigneeName =
        item.assigneeKind() == AssigneeKind.ROLE
            ? roleNames.getOrDefault(item.assigneeRoleId(), "")
            : labelName(empLabels.get(item.assigneeEmployeeId()));
    return new TemplateItemResponse(
        item.id(),
        item.title(),
        item.description(),
        item.assigneeKind(),
        item.assigneeRoleId(),
        item.assigneeEmployeeId(),
        assigneeName,
        item.dueOffsetDays());
  }

  private static String labelName(EmployeeLabel label) {
    return label == null ? "" : label.fullName();
  }
}
