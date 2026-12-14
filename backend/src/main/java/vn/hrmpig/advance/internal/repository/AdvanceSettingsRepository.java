package vn.hrmpig.advance.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.advance.internal.entity.AdvanceSettings;

/** Per-company advance settings repository. */
public interface AdvanceSettingsRepository extends JpaRepository<AdvanceSettings, UUID> {

  /** Finds settings of a company. */
  Optional<AdvanceSettings> findByCompanyId(UUID companyId);
}
