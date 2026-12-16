package vn.hrmpig.onboarding.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.ChecklistStatus;
import vn.hrmpig.onboarding.internal.entity.Checklist;

/** Employee checklists (tenant filters + RLS). */
public interface ChecklistRepository
    extends JpaRepository<Checklist, UUID>, JpaSpecificationExecutor<Checklist> {

  /** Loads and locks a checklist for concurrent item resolution or closure. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Checklist c where c.id = :id")
  Optional<Checklist> findLockedById(@Param("id") UUID id);

  /** Non-cancelled checklist for an employee and kind. */
  Optional<Checklist> findByEmployeeIdAndKindAndStatusNot(
      UUID employeeId, ChecklistKind kind, ChecklistStatus excluded);

  /** Non-cancelled checklists for an employee, newest first. */
  List<Checklist> findByEmployeeIdAndStatusNotOrderByCreatedAtDesc(
      UUID employeeId, ChecklistStatus excluded);
}
