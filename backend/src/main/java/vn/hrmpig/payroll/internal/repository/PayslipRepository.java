package vn.hrmpig.payroll.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import vn.hrmpig.payroll.internal.entity.PayrollRunStatus;
import vn.hrmpig.payroll.internal.entity.Payslip;

/** Payslips of visible companies (RLS filtered). */
public interface PayslipRepository extends JpaRepository<Payslip, UUID> {

  /** Lists all payslips of {@code payRunId} sorted by employee code (exports & totals). */
  List<Payslip> findByPayRunIdOrderByEmployeeCodeAsc(UUID payRunId);

  /** Finds payslips of {@code payRunId} matching an optional case-insensitive search query. */
  @Query(
      """
      select p from Payslip p
      where p.payRunId = :payRunId
        and (:q is null or lower(p.employeeCode) like :q or lower(p.employeeName) like :q)
      order by p.employeeCode asc
      """)
  Page<Payslip> searchInRun(UUID payRunId, String q, Pageable pageable);

  /** Finds one payslip belonging to {@code (payRunId, companyId)}. */
  Optional<Payslip> findByIdAndPayRunIdAndCompanyId(UUID id, UUID payRunId, UUID companyId);

  /** Finds a payslip by {@code (payRunId, employeeId)}. */
  Optional<Payslip> findByPayRunIdAndEmployeeId(UUID payRunId, UUID employeeId);

  /** Loads payslips for a batch of employees in {@code payRunId}. */
  List<Payslip> findByPayRunIdAndEmployeeIdIn(UUID payRunId, Collection<UUID> employeeIds);

  /** Counts payslips currently stored for {@code payRunId}. */
  long countByPayRunId(UUID payRunId);

  /** Bulk-deletes stale payslips for employees no longer present on recalculation (TASK-079). */
  @Modifying
  @Query("delete from Payslip p where p.payRunId = :payRunId and p.employeeId not in :employeeIds")
  void deleteStaleByPayRunId(UUID payRunId, Collection<UUID> employeeIds);

  /** Bulk-deletes all payslips of {@code payRunId} when employee list becomes empty. */
  @Modifying
  @Query("delete from Payslip p where p.payRunId = :payRunId")
  void deleteAllByPayRunId(UUID payRunId);

  /** Lists an employee's payslips from runs with {@code status} (CLOSED only for self-service). */
  @Query(
      """
      select p from Payslip p join PayrollRun r on r.id = p.payRunId
      where p.companyId = :companyId and p.employeeId = :employeeId and r.status = :status
      order by r.month desc
      """)
  List<Payslip> findByEmployeeAndRunStatus(
      UUID companyId, UUID employeeId, PayrollRunStatus status);

  /** Returns distinct linked login account ids of payslips in {@code payRunId}. */
  @Query(
      """
      select distinct p.accountId from Payslip p
      where p.companyId = :companyId and p.payRunId = :payRunId and p.accountId is not null
      """)
  List<UUID> findRecipientAccountIds(UUID companyId, UUID payRunId);
}
