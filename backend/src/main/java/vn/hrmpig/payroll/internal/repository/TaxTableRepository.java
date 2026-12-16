package vn.hrmpig.payroll.internal.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.payroll.internal.entity.TaxTable;
import vn.hrmpig.payroll.internal.entity.TaxTableType;

/** Effective-dated insurance, PIT, and deduction tables of visible companies (RLS filtered). */
public interface TaxTableRepository extends JpaRepository<TaxTable, UUID> {

  /** Lists all tables of {@code companyId} ordered by type and newest effective date. */
  List<TaxTable> findByCompanyIdOrderByTableTypeAscEffectiveFromDesc(UUID companyId);

  /** Lists tables of one {@code tableType} for {@code companyId} newest first. */
  List<TaxTable> findByCompanyIdAndTableTypeOrderByEffectiveFromDesc(
      UUID companyId, TaxTableType tableType);

  /** Finds a table row belonging to {@code companyId}. */
  Optional<TaxTable> findByIdAndCompanyId(UUID id, UUID companyId);

  /** Finds the latest table of {@code tableType} effective on or before {@code effectiveAt}. */
  Optional<TaxTable>
      findFirstByCompanyIdAndTableTypeAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
          UUID companyId, TaxTableType tableType, LocalDate effectiveAt);

  /** Checks whether an entry already exists for {@code (companyId, tableType, effectiveFrom)}. */
  boolean existsByCompanyIdAndTableTypeAndEffectiveFrom(
      UUID companyId, TaxTableType tableType, LocalDate effectiveFrom);

  /** Checks whether another row already uses {@code (companyId, tableType, effectiveFrom)}. */
  boolean existsByCompanyIdAndTableTypeAndEffectiveFromAndIdNot(
      UUID companyId, TaxTableType tableType, LocalDate effectiveFrom, UUID id);
}
