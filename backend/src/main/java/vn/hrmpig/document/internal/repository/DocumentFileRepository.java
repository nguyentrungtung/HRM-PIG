package vn.hrmpig.document.internal.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import vn.hrmpig.document.internal.entity.DocumentFile;

/** Repository for employee document file metadata. */
public interface DocumentFileRepository extends JpaRepository<DocumentFile, UUID> {

  /** Lists documents of an employee in a company ordered newest first. */
  List<DocumentFile> findByCompanyIdAndEmployeeIdOrderByUploadedAtDesc(
      UUID companyId, UUID employeeId);

  /** Lists documents of an employee filtered by document type. */
  List<DocumentFile> findByCompanyIdAndEmployeeIdAndDocTypeIdOrderByUploadedAtDesc(
      UUID companyId, UUID employeeId, UUID docTypeId);

  /** Lists documents of a company expiring within a date range. */
  List<DocumentFile> findByCompanyIdAndExpiresAtBetweenOrderByExpiresAtAsc(
      UUID companyId, LocalDate from, LocalDate to);

  /** Lists documents across companies expiring within a date range, soonest first. */
  List<DocumentFile> findByCompanyIdInAndExpiresAtBetweenOrderByExpiresAtAsc(
      Collection<UUID> companyIds, LocalDate from, LocalDate to);

  /** Lists all documents expiring within a date range across tenants. */
  List<DocumentFile> findByExpiresAtBetweenOrderByExpiresAtAsc(LocalDate from, LocalDate to);

  /** Returns true if any file references the given document type. */
  boolean existsByDocTypeId(UUID docTypeId);
}
