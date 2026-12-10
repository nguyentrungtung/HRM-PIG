package vn.hrmpig.organization.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.hrmpig.organization.internal.entity.Company;

/** Companies visible to the caller (tenant filters + RLS). */
public interface CompanyRepository extends JpaRepository<Company, UUID> {

  /**
   * Locks the company row: changes of its unit tree run one after another, so two concurrent moves
   * cannot build a cycle (SOLUTION §7b).
   */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("select c from Company c where c.id = :id")
  Optional<Company> lockById(@Param("id") UUID id);

  /** Ids of the visible companies. */
  @Query("select c.id from Company c")
  List<UUID> findAllIds();

  /** Visible companies by name. */
  List<Company> findAllByOrderByNameAsc();

  /** Code already used by another company (case-insensitive). */
  boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID exceptId);

  /** Employee-code prefix already used by another company. */
  boolean existsByEmployeeCodePrefixAndIdNot(String prefix, UUID exceptId);
}
