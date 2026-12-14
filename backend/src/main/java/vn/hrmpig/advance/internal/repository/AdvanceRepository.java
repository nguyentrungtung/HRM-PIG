package vn.hrmpig.advance.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.advance.internal.entity.Advance;
import vn.hrmpig.advance.internal.entity.AdvanceStatus;

/** Purchasing advances visible to the caller (tenant filters + RLS). */
public interface AdvanceRepository
    extends JpaRepository<Advance, UUID>, JpaSpecificationExecutor<Advance> {

  /** Locks an advance row for state transitions. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Advance a where a.id = :id")
  Optional<Advance> findForUpdateById(@Param("id") UUID id);

  /** Locks the advance linked to a workflow request. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select a from Advance a where a.workflowRequestId = :requestId")
  Optional<Advance> findForUpdateByWorkflowRequestId(@Param("requestId") UUID requestId);

  /** Finds advances of an employee matching any of {@code statuses}. */
  List<Advance> findByCompanyIdAndSubmitterEmployeeIdAndStatusIn(
      UUID companyId, UUID submitterEmployeeId, Collection<AdvanceStatus> statuses);

  /**
   * Atomically increments and returns the sequence number for {@code companyId} and {@code year}.
   */
  @Query(
      value =
          "insert into adv_code_counter (company_id, year, group_id, last_value)"
              + " values (:companyId, :year, :groupId, 1)"
              + " on conflict (company_id, year) do update"
              + " set last_value = adv_code_counter.last_value + 1"
              + " returning last_value",
      nativeQuery = true)
  long nextSequence(
      @Param("companyId") UUID companyId, @Param("year") int year, @Param("groupId") UUID groupId);
}
