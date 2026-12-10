package vn.hrmpig.identity.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.identity.internal.entity.Role;

/** Roles visible to the caller (tenant filters + RLS). */
public interface RoleRepository extends JpaRepository<Role, UUID> {

  /** Roles of a company by name. */
  List<Role> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Name already used by another role of the company (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID exceptId);

  /** The company has at least one role. */
  boolean existsByCompanyId(UUID companyId);
}
