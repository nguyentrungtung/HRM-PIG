package vn.hrmpig.organization.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.organization.internal.entity.Company;

/** Companies visible to the caller (tenant filters + RLS). */
public interface CompanyRepository extends JpaRepository<Company, UUID> {

  /** Visible companies by name. */
  List<Company> findAllByOrderByNameAsc();

  /** Code already used by another company (case-insensitive). */
  boolean existsByCodeIgnoreCaseAndIdNot(String code, UUID exceptId);

  /** Employee-code prefix already used by another company. */
  boolean existsByEmployeeCodePrefixAndIdNot(String prefix, UUID exceptId);
}
