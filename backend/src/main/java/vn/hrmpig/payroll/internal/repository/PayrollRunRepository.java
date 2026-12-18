package vn.hrmpig.payroll.internal.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import vn.hrmpig.payroll.internal.entity.PayrollRun;

/** Monthly payroll runs of visible companies (RLS filtered). */
public interface PayrollRunRepository extends JpaRepository<PayrollRun, UUID> {

  /** Lists payroll runs of {@code companyId} newest month first. */
  List<PayrollRun> findByCompanyIdOrderByMonthDesc(UUID companyId);

  /** Finds a payroll run by id inside {@code companyId}. */
  Optional<PayrollRun> findByIdAndCompanyId(UUID id, UUID companyId);

  /** Checks whether a payroll run already exists for {@code (companyId, month)}. */
  boolean existsByCompanyIdAndMonth(UUID companyId, LocalDate month);

  /** Locks one payroll run row for state transition or worker update. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from PayrollRun r where r.id = :id and r.companyId = :companyId")
  Optional<PayrollRun> lockByIdAndCompanyId(UUID id, UUID companyId);

  /** Locks the payroll run linked to {@code workflowRequestId} when a decision arrives. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select r from PayrollRun r where r.workflowRequestId = :workflowRequestId")
  Optional<PayrollRun> lockByWorkflowRequestId(UUID workflowRequestId);
}
