package vn.hrmpig.onboarding.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.entity.ChecklistItem;
import vn.hrmpig.onboarding.internal.entity.ChecklistItemStatus;

/** Checklist items (tenant filters + RLS). */
public interface ChecklistItemRepository extends JpaRepository<ChecklistItem, UUID> {

  /** Items of a checklist ordered by position then id. */
  List<ChecklistItem> findByChecklistIdOrderByPositionAscIdAsc(UUID checklistId);

  /** Items of multiple checklists ordered by position then id. */
  List<ChecklistItem> findByChecklistIdInOrderByPositionAscIdAsc(Collection<UUID> checklistIds);

  /** Pending items inside open checklists assigned to the caller's employee id or role ids. */
  @Query(
      "select i from ChecklistItem i join Checklist c on c.id = i.checklistId"
          + " where i.companyId = :companyId and c.status = :checklistStatus"
          + " and i.status = :itemStatus"
          + " and (i.assigneeEmployeeId = :employeeId"
          + "      or (:hasRoles = true and i.assigneeRoleId in :roleIds))"
          + " order by i.dueDate asc, i.position asc")
  List<ChecklistItem> findMyPendingItems(
      @Param("companyId") UUID companyId,
      @Param("checklistStatus") ChecklistStatus checklistStatus,
      @Param("itemStatus") ChecklistItemStatus itemStatus,
      @Param("employeeId") UUID employeeId,
      @Param("hasRoles") boolean hasRoles,
      @Param("roleIds") Collection<UUID> roleIds);
}
