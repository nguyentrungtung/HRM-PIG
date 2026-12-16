package vn.hrmpig.onboarding.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.onboarding.ChecklistKind;
import vn.hrmpig.onboarding.internal.entity.ChecklistTemplate;

/** Company onboarding/offboarding templates (tenant filters + RLS). */
public interface ChecklistTemplateRepository extends JpaRepository<ChecklistTemplate, UUID> {

  /** All templates of a company ordered by kind and name. */
  List<ChecklistTemplate> findByCompanyIdOrderByKindAscNameAsc(UUID companyId);

  /** All templates of a company and kind ordered by name. */
  List<ChecklistTemplate> findByCompanyIdAndKindOrderByNameAsc(UUID companyId, ChecklistKind kind);

  /** Active templates of a company ordered by kind and name. */
  List<ChecklistTemplate> findByCompanyIdAndActiveTrueOrderByKindAscNameAsc(UUID companyId);

  /** Active templates of a company and kind ordered by name. */
  List<ChecklistTemplate> findByCompanyIdAndKindAndActiveTrueOrderByNameAsc(
      UUID companyId, ChecklistKind kind);

  /** Active default template of a company and kind, if configured. */
  Optional<ChecklistTemplate> findByCompanyIdAndKindAndIsDefaultTrueAndActiveTrue(
      UUID companyId, ChecklistKind kind);

  /** Whether a template name already exists for this company and kind. */
  boolean existsByCompanyIdAndKindAndNameIgnoreCase(
      UUID companyId, ChecklistKind kind, String name);

  /** Whether another template of this company and kind already uses the name. */
  boolean existsByCompanyIdAndKindAndNameIgnoreCaseAndIdNot(
      UUID companyId, ChecklistKind kind, String name, UUID exceptId);
}
