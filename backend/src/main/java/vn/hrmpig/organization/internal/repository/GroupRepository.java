package vn.hrmpig.organization.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.organization.internal.entity.OrgGroup;

/** Groups (no tenant filter: the group is above the tenants). */
public interface GroupRepository extends JpaRepository<OrgGroup, UUID> {

  /** The oldest group — the installation's group (Q1). */
  Optional<OrgGroup> findFirstByOrderByCreatedAtAsc();
}
