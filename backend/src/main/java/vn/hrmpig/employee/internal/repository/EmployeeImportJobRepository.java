package vn.hrmpig.employee.internal.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import vn.hrmpig.employee.internal.entity.EmployeeImportJob;

/** Employee imports; RLS limits every query to the caller's companies. */
public interface EmployeeImportJobRepository extends JpaRepository<EmployeeImportJob, UUID> {

  /** Imports in any of these states (unfinished ones after a restart). */
  List<EmployeeImportJob> findByStatusIn(Collection<EmployeeImportJob.Status> statuses);

  /** Removes imports finished before {@code cutoff}; unfinished ones are kept. */
  @Modifying
  @Query("delete from EmployeeImportJob j where j.finishedAt < :cutoff")
  int deleteFinishedBefore(Instant cutoff);
}
