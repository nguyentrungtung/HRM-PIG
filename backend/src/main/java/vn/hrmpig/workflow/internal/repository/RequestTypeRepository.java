package vn.hrmpig.workflow.internal.repository;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import vn.hrmpig.workflow.internal.entity.RequestType;
import vn.hrmpig.workflow.internal.entity.RequestTypeTemplate;

/** Request types visible to the caller (tenant filters + RLS). */
public interface RequestTypeRepository extends JpaRepository<RequestType, UUID> {

  /** Types of a company. */
  List<RequestType> findByCompanyId(UUID companyId);

  /** Name already used by another type of the company (case-insensitive). */
  boolean existsByCompanyIdAndNameIgnoreCaseAndIdNot(UUID companyId, String name, UUID exceptId);

  /** The company already has this template. */
  boolean existsByCompanyIdAndTemplateCode(UUID companyId, RequestTypeTemplate templateCode);

  /** Loads the company's template type, if present. */
  Optional<RequestType> findByCompanyIdAndTemplateCode(
      UUID companyId, RequestTypeTemplate templateCode);

  /** A type to change, locked until commit; version still bumps on field/step edits. */
  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<RequestType> findForUpdateById(UUID id);
}
