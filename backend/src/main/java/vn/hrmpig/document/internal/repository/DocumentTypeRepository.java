package vn.hrmpig.document.internal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.DocumentType;

/** Repository for company document types. */
public interface DocumentTypeRepository extends JpaRepository<DocumentType, UUID> {

  /** Lists all document types for a company ordered by name. */
  List<DocumentType> findByCompanyIdOrderByNameAsc(UUID companyId);

  /** Lists all document types across multiple companies. */
  List<DocumentType> findByCompanyIdIn(Collection<UUID> companyIds);

  /** Lists active document types for a company ordered by name. */
  List<DocumentType> findByCompanyIdAndActiveTrueOrderByNameAsc(UUID companyId);

  /** Finds a document type by company and code. */
  Optional<DocumentType> findByCompanyIdAndCode(UUID companyId, String code);

  /** Returns true if any document type exists for the company. */
  boolean existsByCompanyId(UUID companyId);
}
