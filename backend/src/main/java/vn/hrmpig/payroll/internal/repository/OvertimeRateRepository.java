package vn.hrmpig.payroll.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.payroll.internal.entity.OvertimeRate;

/** Company overtime multipliers (RLS filtered). */
public interface OvertimeRateRepository extends JpaRepository<OvertimeRate, UUID> {

  /** Finds the saved overtime multipliers of {@code companyId}. */
  Optional<OvertimeRate> findByCompanyId(UUID companyId);
}
