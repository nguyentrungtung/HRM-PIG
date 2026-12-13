package vn.hrmpig.attendance.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.attendance.internal.entity.AttendanceImportBatch;

/** Import batch history scoped by company RLS. */
public interface AttendanceImportBatchRepository
    extends JpaRepository<AttendanceImportBatch, UUID> {

  /** Lists recent import batches of a company. */
  List<AttendanceImportBatch> findTop20ByCompanyIdOrderByCreatedAtDesc(UUID companyId);
}
