package vn.hrmpig.onboarding.internal.dto;

import java.util.List;
import java.util.UUID;

/** Roles and working employees selectable as checklist item assignees in a company. */
public record AssigneeOptionsResponse(List<RoleItem> roles, List<EmployeeItem> employees) {

  /** Selectable company role. */
  public record RoleItem(UUID id, String name, String templateCode) {}

  /** Selectable active employee. */
  public record EmployeeItem(UUID id, String code, String fullName) {}
}
