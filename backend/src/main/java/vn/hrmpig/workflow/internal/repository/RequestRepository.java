package vn.hrmpig.workflow.internal.repository;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.workflow.internal.entity.Request;
import vn.hrmpig.workflow.internal.entity.RequestStatus;

/** Requests visible to the caller (tenant filters + RLS). */
public interface RequestRepository extends JpaRepository<Request, UUID> {

  /** A request to decide or cancel, locked until commit so two decisions cannot both win. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Request> findForUpdateById(UUID id);

  /** Requests sent by an account in a company, newest first. */
  Page<Request> findByCompanyIdAndSubmitterAccountIdOrderBySubmittedAtDesc(
      UUID companyId, UUID submitterAccountId, Pageable pageable);

  /** The same, with one status. */
  Page<Request> findByCompanyIdAndSubmitterAccountIdAndStatusOrderBySubmittedAtDesc(
      UUID companyId, UUID submitterAccountId, RequestStatus status, Pageable pageable);

  /** Whether any request has ever been sent with this type. */
  boolean existsByRequestTypeId(UUID requestTypeId);

  /**
   * Requests of the type an employee sent for days in {@code [from, to]} that still count against
   * the monthly quota: not cancelled, rejected or revoked (TASK-036 AC16).
   */
  @Query(
      "select count(r) from Request r where r.requestTypeId = :typeId"
          + " and r.submitterEmployeeId = :employeeId and r.fromDate between :from and :to"
          + " and r.status not in (vn.hrmpig.workflow.internal.entity.RequestStatus.CANCELLED,"
          + " vn.hrmpig.workflow.internal.entity.RequestStatus.REJECTED,"
          + " vn.hrmpig.workflow.internal.entity.RequestStatus.REVOKED)")
  long countTowardsQuota(
      @Param("typeId") UUID typeId,
      @Param("employeeId") UUID employeeId,
      @Param("from") LocalDate from,
      @Param("to") LocalDate to);

  /** Open requests whose waiting step names the account, oldest first. */
  @Query(
      "select r from Request r join r.approvers a where r.companyId = :companyId"
          + " and a.accountId = :accountId and a.position = r.currentStep"
          + " and r.status in (vn.hrmpig.workflow.internal.entity.RequestStatus.PENDING,"
          + " vn.hrmpig.workflow.internal.entity.RequestStatus.IN_REVIEW)"
          + " order by r.submittedAt")
  Page<Request> findWaitingFor(
      @Param("companyId") UUID companyId, @Param("accountId") UUID accountId, Pageable pageable);

  /** True when at least one open request is waiting for {@code accountId} at its current step. */
  @Query(
      "select count(r) > 0 from Request r join r.approvers a where r.companyId = :companyId"
          + " and a.accountId = :accountId and a.position = r.currentStep"
          + " and r.status in (vn.hrmpig.workflow.internal.entity.RequestStatus.PENDING,"
          + " vn.hrmpig.workflow.internal.entity.RequestStatus.IN_REVIEW)")
  boolean existsWaitingFor(@Param("companyId") UUID companyId, @Param("accountId") UUID accountId);

  /** Claims a request without waiting on rows locked by concurrent decisions. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
  @Query("select r from Request r where r.id = :id")
  Optional<Request> findForUpdateSkipLockedById(@Param("id") UUID id);

  /** Open requests whose current step has been pending since {@code cutoff} and un-reminded. */
  @Query(
      "select r.id from Request r join r.steps s"
          + " where r.status in (vn.hrmpig.workflow.internal.entity.RequestStatus.PENDING,"
          + " vn.hrmpig.workflow.internal.entity.RequestStatus.IN_REVIEW)"
          + " and s.state = vn.hrmpig.workflow.internal.entity.StepState.PENDING"
          + " and s.remindedAt is null and s.openedAt is not null and s.openedAt <= :cutoff")
  List<UUID> findOpenStepIdsPendingReminder(@Param("cutoff") Instant cutoff);
}
