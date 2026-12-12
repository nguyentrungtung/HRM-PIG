package vn.hrmpig.leave.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.leave.internal.entity.LeavePolicy;

/** Company leave policies (RLS filtered). */
public interface LeavePolicyRepository extends JpaRepository<LeavePolicy, UUID> {

  /** Policy of {@code companyId}, if configured. */
  Optional<LeavePolicy> findByCompanyId(UUID companyId);
}
