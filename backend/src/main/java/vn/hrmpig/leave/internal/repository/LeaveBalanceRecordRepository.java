package vn.hrmpig.leave.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.leave.internal.entity.LeaveBalanceRecord;

/** Yearly leave ledgers of employees (RLS filtered). */
public interface LeaveBalanceRecordRepository extends JpaRepository<LeaveBalanceRecord, UUID> {

  /** Ledger of an employee in a year. */
  Optional<LeaveBalanceRecord> findByEmployeeIdAndYear(UUID employeeId, int year);

  /** All ledgers of a company in a year. */
  List<LeaveBalanceRecord> findByCompanyIdAndYear(UUID companyId, int year);

  /** Locks an employee's yearly ledger row before deducting or adjusting. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select b from LeaveBalanceRecord b where b.employeeId = :employeeId and b.year = :year")
  Optional<LeaveBalanceRecord> findForUpdateByEmployeeIdAndYear(
      @Param("employeeId") UUID employeeId, @Param("year") int year);

  /** Serialises first-time creation of an employee's yearly ledger for the current transaction. */
  @Query(
      value = "select 1 from pg_advisory_xact_lock(hashtextextended(:lockKey, 0))",
      nativeQuery = true)
  int acquireLedgerLock(@Param("lockKey") String lockKey);
}
