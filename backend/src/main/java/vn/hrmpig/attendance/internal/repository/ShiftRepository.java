package vn.hrmpig.attendance.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.Shift;

/** Work shifts of visible companies (RLS filtered). */
public interface ShiftRepository extends JpaRepository<Shift, UUID> {

  /** Shifts of a company ordered by start time then name. */
  List<Shift> findByCompanyIdOrderByStartTimeAscNameAsc(UUID companyId);

  /** Checks duplicate shift name within a company (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID exceptId);
}
