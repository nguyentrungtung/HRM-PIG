package vn.hrmpig.payroll.internal.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.payroll.internal.entity.BankExportTemplate;

/** Bank payment Excel export templates of visible companies (RLS filtered). */
public interface BankExportTemplateRepository extends JpaRepository<BankExportTemplate, UUID> {

  /** Lists bank export templates of {@code companyId}, default first then alphabetically. */
  List<BankExportTemplate> findByCompanyIdOrderByIsDefaultDescNameAsc(UUID companyId);

  /** Finds a template by id inside {@code companyId}. */
  Optional<BankExportTemplate> findByIdAndCompanyId(UUID id, UUID companyId);

  /** Finds the company's current default template, if configured. */
  Optional<BankExportTemplate> findByCompanyIdAndIsDefaultTrue(UUID companyId);

  /** Checks case-insensitive template name uniqueness inside {@code companyId}. */
  boolean existsByCompanyIdAndNameIgnoreCase(UUID companyId, String name);

  /** Checks case-insensitive template name uniqueness excluding {@code id}. */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID id);
}
