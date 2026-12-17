package vn.hrmpig.correspondence.internal.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.correspondence.internal.entity.AssignmentStatus;
import vn.hrmpig.correspondence.internal.entity.CorrespondenceAssignment;

/** Incoming letter handling assignments scoped by tenant filter and RLS. */
public interface CorrespondenceAssignmentRepository
    extends JpaRepository<CorrespondenceAssignment, UUID> {

  /** Lists handling turns of one incoming letter ordered by position. */
  List<CorrespondenceAssignment> findByLetterIdOrderByPositionAsc(UUID letterId);

  /** Batch-loads handling turns for a page of incoming letters ordered by position. */
  List<CorrespondenceAssignment> findByLetterIdInOrderByPositionAsc(Collection<UUID> letterIds);

  /** Returns the highest assigned turn position for {@code letterId}, or {@code 0} when none. */
  @Query(
      "select coalesce(max(a.position), 0) from CorrespondenceAssignment a"
          + " where a.letterId = :letterId")
  int maxPosition(@Param("letterId") UUID letterId);

  /** Checks whether {@code letterId} has any assignment in {@code status}. */
  boolean existsByLetterIdAndStatus(UUID letterId, AssignmentStatus status);

  /** Checks whether {@code assigneeAccountId} has been assigned to {@code letterId}. */
  boolean existsByLetterIdAndAssigneeAccountId(UUID letterId, UUID assigneeAccountId);

  /** Returns letter ids assigned to {@code accountId} in {@code companyId}. */
  @Query(
      "select distinct a.letterId from CorrespondenceAssignment a"
          + " where a.companyId = :companyId and a.assigneeAccountId = :accountId")
  Set<UUID> findLetterIdsByCompanyIdAndAssigneeAccountId(
      @Param("companyId") UUID companyId, @Param("accountId") UUID accountId);

  /** Returns letter ids assigned to employees in any unit of {@code unitIds}. */
  @Query(
      "select distinct a.letterId from CorrespondenceAssignment a"
          + " where a.companyId = :companyId and a.assigneeUnitId in :unitIds")
  Set<UUID> findLetterIdsByCompanyIdAndAssigneeUnitIdIn(
      @Param("companyId") UUID companyId, @Param("unitIds") Collection<UUID> unitIds);

  /** Returns incoming letter ids that currently have at least one overdue pending turn. */
  @Query(
      "select distinct a.letterId from CorrespondenceAssignment a"
          + " where a.companyId = :companyId"
          + " and a.status = vn.hrmpig.correspondence.internal.entity.AssignmentStatus.PENDING"
          + " and a.dueDate < :today")
  Set<UUID> findOverdueLetterIds(
      @Param("companyId") UUID companyId, @Param("today") LocalDate today);

  /** Finds unreminded pending assignment ids whose due date is strictly before {@code today}. */
  @Query(
      "select a.id from CorrespondenceAssignment a"
          + " where a.status = vn.hrmpig.correspondence.internal.entity.AssignmentStatus.PENDING"
          + " and a.dueDate < :today and a.remindedAt is null")
  List<UUID> findOverdueCandidateIds(@Param("today") LocalDate today);

  /** Locks one assignment without waiting if another worker already holds it. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "0"))
  @Query("select a from CorrespondenceAssignment a where a.id = :id")
  Optional<CorrespondenceAssignment> findForUpdateSkipLockedById(@Param("id") UUID id);
}
