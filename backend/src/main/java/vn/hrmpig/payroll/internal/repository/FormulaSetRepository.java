package vn.hrmpig.payroll.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.payroll.internal.entity.FormulaSet;

/** Versioned formula sets of visible companies (RLS filtered). */
public interface FormulaSetRepository extends JpaRepository<FormulaSet, UUID> {

  /** Returns the currently active formula set of {@code companyId}. */
  Optional<FormulaSet> findByCompanyIdAndActiveTrue(UUID companyId);

  /** Finds a specific version belonging to {@code companyId}. */
  Optional<FormulaSet> findByIdAndCompanyId(UUID id, UUID companyId);

  /** Lists all versions of {@code companyId} newest first. */
  Page<FormulaSet> findByCompanyIdOrderByVersionNumberDesc(UUID companyId, Pageable pageable);

  /** Highest version number persisted for {@code companyId}, or 0 when none exists. */
  @Query(
      "select coalesce(max(f.versionNumber), 0) from FormulaSet f where f.companyId = :companyId")
  int maxVersionNumber(@Param("companyId") UUID companyId);
}
