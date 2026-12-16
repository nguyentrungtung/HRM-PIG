package vn.hrmpig.organization.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.organization.internal.entity.UnitType;

/**
 * Group-wide organization chart payload (US-29, TASK-042).
 *
 * @param companies companies of the group with active primary headcount
 * @param units flat unit nodes linked via {@code parentId}
 */
public record OrgChartResponse(List<CompanyNode> companies, List<UnitNode> units) {

  /**
   * Root company node on the organization chart.
   *
   * @param id company id
   * @param code company code
   * @param name company name
   * @param employeeCount active primary employees in the company
   */
  public record CompanyNode(UUID id, String code, String name, long employeeCount) {}

  /**
   * Unit node on the organization chart.
   *
   * @param id unit id
   * @param companyId owning company id
   * @param parentId parent unit id, or {@code null} for top-level units
   * @param code unit code
   * @param name unit name
   * @param type branch or department
   * @param headEmployeeId active head employee id, or {@code null}
   * @param headName active head full name, or {@code null}
   * @param directEmployeeCount active primary employees directly in this unit
   * @param totalEmployeeCount active primary employees in this unit and its descendants
   */
  public record UnitNode(
      UUID id,
      UUID companyId,
      UUID parentId,
      String code,
      String name,
      UnitType type,
      UUID headEmployeeId,
      String headName,
      long directEmployeeCount,
      long totalEmployeeCount) {}
}
