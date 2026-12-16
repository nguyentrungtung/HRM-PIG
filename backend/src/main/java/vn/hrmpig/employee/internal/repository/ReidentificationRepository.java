package vn.hrmpig.employee.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.employee.internal.entity.ReidentificationEntry;

/** Encrypted re-identification records (RLS filtered). */
public interface ReidentificationRepository extends JpaRepository<ReidentificationEntry, UUID> {

  /** Finds the encrypted re-identification entry for a {@code PSN} code. */
  Optional<ReidentificationEntry> findByPseudonym(String pseudonym);

  /** True when the employee already has a re-identification entry. */
  boolean existsByEmployeeId(UUID employeeId);

  /** Serialises the weekly pseudonymization job across nodes within the current transaction. */
  @Query(
      value = "select 1 from pg_advisory_xact_lock(hashtextextended(:lockKey, 0))",
      nativeQuery = true)
  int acquireAdvisoryLock(@Param("lockKey") String lockKey);
}
