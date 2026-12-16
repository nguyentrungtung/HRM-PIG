package vn.hrmpig.attendance.internal.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.attendance.internal.entity.Timesheet;

/** Monthly timesheets of visible companies (RLS filtered). */
public interface TimesheetRepository extends JpaRepository<Timesheet, UUID> {

  /** The timesheet of a company-month; {@code month} is the first day. */
  Optional<Timesheet> findByCompanyIdAndMonth(UUID companyId, LocalDate month);

  /** Serialises first-time creation of a company-month timesheet for the current transaction. */
  @Query(
      value = "select 1 from pg_advisory_xact_lock(hashtextextended(:lockKey, 0))",
      nativeQuery = true)
  int acquireMonthLock(@Param("lockKey") String lockKey);

  /** The same, locked until the transaction ends so two recomputes or edits queue up. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select t from Timesheet t where t.companyId = :companyId and t.month = :month")
  Optional<Timesheet> lockByCompanyIdAndMonth(
      @Param("companyId") UUID companyId, @Param("month") LocalDate month);

  /** Whether a month from {@code from} to {@code to} (first days) has {@code status}. */
  boolean existsByCompanyIdAndStatusAndMonthBetween(
      UUID companyId, Timesheet.Status status, LocalDate from, LocalDate to);

  /** First days of the company's closed months. */
  @Query(
      "select t.month from Timesheet t where t.companyId = :companyId"
          + " and t.status = vn.hrmpig.attendance.internal.entity.Timesheet.Status.CLOSED")
  List<LocalDate> closedMonths(@Param("companyId") UUID companyId);

  /** Drafts of a company, oldest first. */
  List<Timesheet> findByCompanyIdAndStatusOrderByMonthAsc(UUID companyId, Timesheet.Status status);
}
