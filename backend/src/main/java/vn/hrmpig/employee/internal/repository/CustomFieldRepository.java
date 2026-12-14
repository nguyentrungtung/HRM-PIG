package vn.hrmpig.employee.internal.repository;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.employee.internal.entity.CustomField;

/** Custom fields; RLS limits every query to the caller's companies. */
public interface CustomFieldRepository extends JpaRepository<CustomField, UUID> {

  /** Active fields of a company in form order. */
  List<CustomField> findByCompanyIdAndActiveTrueOrderByPositionAscNameAsc(UUID companyId);

  /** How many active fields the company has. */
  long countByCompanyIdAndActiveTrue(UUID companyId);

  /** Whether another active field of the company has this name, ignoring case. */
  boolean existsByCompanyIdAndActiveTrueAndNameIgnoreCaseAndIdNot(
      UUID companyId, String name, UUID id);
}
