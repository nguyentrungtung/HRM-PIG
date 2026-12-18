package vn.hrmpig.attendance.internal.repository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;

/** Attendance punch records scoped by company RLS. */
public interface AttendancePunchRepository extends JpaRepository<AttendancePunch, UUID> {

  /** Lists punches of an employee within a work-date range ordered chronologically. */
  List<AttendancePunch> findByCompanyIdAndEmployeeIdAndWorkDateBetweenOrderByPunchedAtAsc(
      UUID companyId, UUID employeeId, LocalDate from, LocalDate to);

  /** Finds the unique punch of an employee at an exact second (idempotent web punch, AC5). */
  Optional<AttendancePunch> findByCompanyIdAndEmployeeIdAndPunchedAt(
      UUID companyId, UUID employeeId, Instant punchedAt);

  /** Punches of every employee of a company within a work-date range (TASK-036). */
  List<AttendancePunch> findByCompanyIdAndWorkDateBetween(
      UUID companyId, LocalDate from, LocalDate to);

  /**
   * Clears client IP and GPS coordinates for punches belonging to closed timesheets whose {@code
   * closed_at} is strictly before {@code cutoff} (US-52 AC4, TASK-073).
   */
  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query(
      value =
          "update att_punch p set client_ip = null, latitude = null, longitude = null from"
              + " att_timesheet t where p.company_id = :companyId and t.company_id = p.company_id"
              + " and t.status = 'CLOSED' and t.closed_at is not null and t.closed_at < :cutoff and"
              + " p.work_date >= t.month and p.work_date < (t.month + interval '1 month')::date and"
              + " (p.client_ip is not null or p.latitude is not null or p.longitude is not null)",
      nativeQuery = true)
  int purgeExpiredLocationsForCompany(
      @Param("companyId") UUID companyId, @Param("cutoff") Instant cutoff);
}
