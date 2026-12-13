package vn.hrmpig.attendance.internal.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.AttendancePunch;

/** Attendance punch records scoped by company RLS. */
public interface AttendancePunchRepository extends JpaRepository<AttendancePunch, UUID> {

  /** Lists punches of an employee within a work-date range ordered chronologically. */
  List<AttendancePunch> findByCompanyIdAndEmployeeIdAndWorkDateBetweenOrderByPunchedAtAsc(
      UUID companyId, UUID employeeId, LocalDate from, LocalDate to);
}
