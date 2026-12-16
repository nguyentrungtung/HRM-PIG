package vn.hrmpig.employee.internal.repository;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.employee.internal.entity.PrivacySettings;

/** Per-company privacy retention settings (RLS filtered). */
public interface PrivacySettingsRepository extends JpaRepository<PrivacySettings, UUID> {

  /** Settings of {@code companyId}, if customized. */
  Optional<PrivacySettings> findByCompanyId(UUID companyId);
}
