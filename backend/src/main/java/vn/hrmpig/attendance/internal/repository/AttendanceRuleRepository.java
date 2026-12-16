package vn.hrmpig.attendance.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.AttendanceRule;

/** Timesheet rules of visible companies (RLS filtered). */
public interface AttendanceRuleRepository extends JpaRepository<AttendanceRule, UUID> {

  /** The rule a company saved, if any. */
  Optional<AttendanceRule> findByCompanyId(UUID companyId);
}
