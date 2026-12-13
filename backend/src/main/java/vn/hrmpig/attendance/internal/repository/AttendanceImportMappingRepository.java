package vn.hrmpig.attendance.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;

/** Timekeeper column mappings scoped by company RLS. */
public interface AttendanceImportMappingRepository
    extends JpaRepository<AttendanceImportMapping, UUID> {

  /** Lists mappings of a company ordered by name. */
  List<AttendanceImportMapping> findByCompanyIdOrderByNameAsc(UUID companyId);
}
