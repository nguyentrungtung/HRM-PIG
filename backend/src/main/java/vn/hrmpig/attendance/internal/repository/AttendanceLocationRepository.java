package vn.hrmpig.attendance.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.AttendanceLocation;

/** Attendance location configs scoped by company RLS. */
public interface AttendanceLocationRepository extends JpaRepository<AttendanceLocation, UUID> {

  /** Lists all location configs of a company ordered by creation time. */
  List<AttendanceLocation> findByCompanyIdOrderByCreatedAtAsc(UUID companyId);

  /** Finds the location config of a specific unit. */
  Optional<AttendanceLocation> findByUnitId(UUID unitId);

  /** Finds location configs for any unit in {@code unitIds}. */
  List<AttendanceLocation> findByUnitIdIn(Collection<UUID> unitIds);
}
