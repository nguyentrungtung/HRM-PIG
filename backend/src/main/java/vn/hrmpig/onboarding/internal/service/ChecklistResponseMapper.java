package vn.hrmpig.onboarding.internal.service;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import vn.hrmpig.employee.EmployeeFacade;
import vn.hrmpig.employee.EmployeeLabel;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.identity.IdentityFacade;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.dto.AssignedItemResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistDetailResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistItemResponse;
import vn.hrmpig.onboarding.internal.dto.ChecklistSummaryResponse;
import vn.hrmpig.onboarding.internal.entity.AssigneeKind;
import vn.hrmpig.onboarding.internal.entity.Checklist;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;

/** Batch-maps checklists and items with resolved employee and role names. */
@Component
class ChecklistResponseMapper {

  private final IdentityFacade identity;
  private final EmployeeFacade employees;
  private final OnboardingGuard guard;

  ChecklistResponseMapper(
      IdentityFacade identity, EmployeeFacade employees, OnboardingGuard guard) {
    this.identity = identity;
    this.employees = employees;
    this.guard = guard;
  }

  ChecklistDetailResponse toDetail(
      CallerAccess caller, Checklist checklist, List<ChecklistItem> items) {
    NameLookup lookup = resolveNames(List.of(checklist), items);
    OnboardingGuard.CallerAssignee assignee =
        guard.callerAssignee(caller, checklist.getCompanyId());
    boolean canManage = guard.canManageChecklist(caller, checklist);
    boolean canView = caller.can(checklist.getCompanyId(), Feature.ONBOARDING, Action.VIEW);
    boolean open = checklist.getStatus() == ChecklistStatus.OPEN;
    List<ChecklistItemResponse> itemResponses =
        items.stream().map(i -> mapItem(i, lookup, open, canManage, canView, assignee)).toList();
    int resolved = countResolved(items);
    boolean canClose = open && canManage;
    EmployeeLabel emp = lookup.employees().get(checklist.getEmployeeId());
    return new ChecklistDetailResponse(
        checklist.getId(),
        checklist.getCompanyId(),
        checklist.getEmployeeId(),
        emp == null ? "" : emp.code(),
        emp == null ? "" : emp.fullName(),
        checklist.getTemplateId(),
        checklist.getKind(),
        checklist.getReferenceDate(),
        checklist.getStatus(),
        items.size(),
        resolved,
        canManage,
        canClose,
        checklist.getClosedAt(),
        checklist.getClosedByEmail(),
        itemResponses);
  }

  List<ChecklistSummaryResponse> toSummaries(
      List<Checklist> checklists, List<ChecklistItem> allItems) {
    if (checklists.isEmpty()) {
      return List.of();
    }
    NameLookup lookup = resolveNames(checklists, List.of());
    Map<UUID, List<ChecklistItem>> byChecklist =
        allItems.stream().collect(Collectors.groupingBy(ChecklistItem::getChecklistId));
    return checklists.stream()
        .map(c -> {
          List<ChecklistItem> items = byChecklist.getOrDefault(c.getId(), List.of());
          EmployeeLabel emp = lookup.employees().get(c.getEmployeeId());
          return new ChecklistSummaryResponse(
              c.getId(),
              c.getCompanyId(),
              c.getEmployeeId(),
              emp == null ? "" : emp.code(),
              emp == null ? "" : emp.fullName(),
              c.getKind(),
              c.getReferenceDate(),
              c.getStatus(),
              items.size(),
              countResolved(items));
        })
        .toList();
  }

  List<AssignedItemResponse> toAssignedItems(
      List<ChecklistItem> items, List<Checklist> checklists) {
    if (items.isEmpty()) {
      return List.of();
    }
    NameLookup lookup = resolveNames(checklists, items);
    Map<UUID, Checklist> checklistById = new HashMap<>();
    for (Checklist c : checklists) {
      checklistById.put(c.getId(), c);
    }
    return items.stream()
        .map(i -> {
          Checklist c = checklistById.get(i.getChecklistId());
          EmployeeLabel subject = c == null ? null : lookup.employees().get(c.getEmployeeId());
          return new AssignedItemResponse(
              i.getId(),
              i.getChecklistId(),
              c == null ? null : c.getKind(),
              c == null ? null : c.getEmployeeId(),
              subject == null ? "" : subject.code(),
              subject == null ? "" : subject.fullName(),
              i.getSourceKind(),
              i.getTitle(),
              i.getAssetId(),
              i.getAssetCode(),
              i.getDueDate(),
              assigneeName(i, lookup));
        })
        .toList();
  }

  private NameLookup resolveNames(List<Checklist> checklists, List<ChecklistItem> items) {
    Set<UUID> empIds = new HashSet<>();
    Set<UUID> roleIds = new HashSet<>();
    for (Checklist c : checklists) {
      empIds.add(c.getEmployeeId());
    }
    for (ChecklistItem item : items) {
      if (item.getAssigneeEmployeeId() != null) {
        empIds.add(item.getAssigneeEmployeeId());
      }
      if (item.getAssigneeRoleId() != null) {
        roleIds.add(item.getAssigneeRoleId());
      }
    }
    return new NameLookup(employees.employeeLabels(empIds), identity.roleNamesByIds(roleIds));
  }

  private ChecklistItemResponse mapItem(
      ChecklistItem item,
      NameLookup lookup,
      boolean checklistOpen,
      boolean canManage,
      boolean canView,
      OnboardingGuard.CallerAssignee assignee) {
    boolean pending = item.getStatus() == ChecklistItemStatus.PENDING;
    boolean canComplete =
        checklistOpen && pending && (canManage || (canView && guard.isAssignedTo(item, assignee)));
    boolean canSkip = checklistOpen && pending && canManage;
    return new ChecklistItemResponse(
        item.getId(),
        item.getPosition(),
        item.getSourceKind(),
        item.getTitle(),
        item.getDescription(),
        item.getAssigneeKind(),
        item.getAssigneeRoleId(),
        item.getAssigneeEmployeeId(),
        assigneeName(item, lookup),
        item.getAssetId(),
        item.getAssetCode(),
        item.getDueDate(),
        item.getStatus(),
        item.getCompletedAt(),
        item.getCompletedByEmail(),
        item.getNote(),
        item.getSkipReason(),
        canComplete,
        canSkip);
  }

  private static String assigneeName(ChecklistItem item, NameLookup lookup) {
    if (item.getAssigneeKind() == AssigneeKind.ROLE) {
      return lookup.roles().getOrDefault(item.getAssigneeRoleId(), "");
    }
    EmployeeLabel label = lookup.employees().get(item.getAssigneeEmployeeId());
    return label == null ? "" : label.fullName();
  }

  static int countResolved(List<ChecklistItem> items) {
    return (int) items.stream().filter(i -> i.getStatus() != ChecklistItemStatus.PENDING).count();
  }

  private record NameLookup(Map<UUID, EmployeeLabel> employees, Map<UUID, String> roles) {}
}
