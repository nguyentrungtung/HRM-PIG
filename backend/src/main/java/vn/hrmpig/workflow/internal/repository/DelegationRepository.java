package vn.hrmpig.workflow.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.workflow.internal.entity.Delegation;

/** Approval delegations visible to the caller (tenant filters + RLS). */
public interface DelegationRepository extends JpaRepository<Delegation, UUID> {

  /** Delegations created by {@code delegatorAccountId} in {@code companyId}, newest first. */
  List<Delegation> findByCompanyIdAndDelegatorAccountIdOrderByFromDateDescCreatedAtDesc(
      UUID companyId, UUID delegatorAccountId);

  /** Delegations assigned to {@code delegateAccountId} in {@code companyId}, newest first. */
  List<Delegation> findByCompanyIdAndDelegateAccountIdOrderByFromDateDescCreatedAtDesc(
      UUID companyId, UUID delegateAccountId);

  /** True if {@code delegatorAccountId} already has an active delegation overlapping the range. */
  @Query(
      "select count(d) > 0 from Delegation d where d.companyId = :companyId"
          + " and d.delegatorAccountId = :delegatorAccountId"
          + " and d.status = vn.hrmpig.workflow.internal.entity.DelegationStatus.ACTIVE"
          + " and d.fromDate <= :toDate and d.toDate >= :fromDate")
  boolean existsOverlap(
      @Param("companyId") UUID companyId,
      @Param("delegatorAccountId") UUID delegatorAccountId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /** True if {@code accountId} currently receives an active delegation overlapping the range. */
  @Query(
      "select count(d) > 0 from Delegation d where d.companyId = :companyId"
          + " and d.delegateAccountId = :accountId"
          + " and d.status = vn.hrmpig.workflow.internal.entity.DelegationStatus.ACTIVE"
          + " and d.fromDate <= :toDate and d.toDate >= :fromDate")
  boolean existsChainIncoming(
      @Param("companyId") UUID companyId,
      @Param("accountId") UUID accountId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /** True if {@code accountId} already delegates to someone else overlapping the range. */
  @Query(
      "select count(d) > 0 from Delegation d where d.companyId = :companyId"
          + " and d.delegatorAccountId = :accountId"
          + " and d.status = vn.hrmpig.workflow.internal.entity.DelegationStatus.ACTIVE"
          + " and d.fromDate <= :toDate and d.toDate >= :fromDate")
  boolean existsChainOutgoing(
      @Param("companyId") UUID companyId,
      @Param("accountId") UUID accountId,
      @Param("fromDate") LocalDate fromDate,
      @Param("toDate") LocalDate toDate);

  /** Active delegations on {@code today} for any of {@code delegatorAccountIds}. */
  @Query(
      "select d from Delegation d where d.companyId = :companyId"
          + " and d.status = vn.hrmpig.workflow.internal.entity.DelegationStatus.ACTIVE"
          + " and d.delegatorAccountId in :delegatorAccountIds"
          + " and d.fromDate <= :today and d.toDate >= :today")
  List<Delegation> findActiveOnDate(
      @Param("companyId") UUID companyId,
      @Param("delegatorAccountIds") Collection<UUID> delegatorAccountIds,
      @Param("today") LocalDate today);

  /** True when {@code delegateAccountId} has an active incoming delegation today. */
  @Query(
      "select count(d) > 0 from Delegation d where d.companyId = :companyId"
          + " and d.delegateAccountId = :delegateAccountId"
          + " and d.status = vn.hrmpig.workflow.internal.entity.DelegationStatus.ACTIVE"
          + " and d.fromDate <= :today and d.toDate >= :today")
  boolean existsActiveForDelegate(
      @Param("companyId") UUID companyId,
      @Param("delegateAccountId") UUID delegateAccountId,
      @Param("today") LocalDate today);
}
