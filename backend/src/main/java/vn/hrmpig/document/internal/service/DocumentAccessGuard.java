package vn.hrmpig.document.internal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import vn.hrmpig.audit.AuditAction;
import vn.hrmpig.audit.AuditEntry;
import vn.hrmpig.audit.AuditFacade;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.internal.entity.DocumentFile;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.repository.DocumentFileRepository;
import vn.hrmpig.document.internal.repository.DocumentTypeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.shared.BusinessException;

/** Permission, data-scope, and audit-log helper for employee documents (BR-20, BR-23). */
@Component
class DocumentAccessGuard {

  private static final String AUDIT_ENTITY = "DOCUMENT";
  private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

  private final DocumentFileRepository files;
  private final DocumentTypeRepository types;
  private final EmployeeScopeLookup employees;
  private final CurrentAccess access;
  private final AuditFacade audit;
  private final Clock clock;

  DocumentAccessGuard(
      DocumentFileRepository files,
      DocumentTypeRepository types,
      EmployeeScopeLookup employees,
      CurrentAccess access,
      AuditFacade audit,
      Clock clock) {
    this.files = files;
    this.types = types;
    this.employees = employees;
    this.access = access;
    this.audit = audit;
    this.clock = clock;
  }

  CallerAccess requireCaller() {
    return access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
  }

  EmployeeScopeLookup.EmployeeScope requireEmployeeAccess(
      CallerAccess caller, UUID employeeId, Action action) {
    EmployeeScopeLookup.EmployeeScope emp =
        employees
            .find(employeeId)
            .orElseThrow(
                () -> new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Employee not found"));
    if (!caller.can(emp.companyId(), Feature.DOCUMENTS, action)
        || !caller.reaches(emp.companyId(), emp.unitId(), emp.accountId())) {
      throw new AccessDeniedException("Not authorized for employee documents");
    }
    return emp;
  }

  DocumentFile requireReadableFile(CallerAccess caller, UUID documentId) {
    DocumentFile file = findFile(documentId);
    EmployeeScopeLookup.EmployeeScope emp =
        requireEmployeeAccess(caller, file.getEmployeeId(), Action.VIEW);
    DocumentType type = loadType(file.getDocTypeId());
    LocalDate today = LocalDate.now(clock.withZone(ZONE));
    requireRetentionAccess(caller, emp, type, today);
    requireSensitiveIfNeeded(caller, emp, type, today);
    return file;
  }

  DocumentFile findFile(UUID documentId) {
    return files
        .findById(documentId)
        .orElseThrow(
            () -> new BusinessException(DocumentErrorCode.DOC_NOT_FOUND, "Document not found"));
  }

  DocumentType loadType(UUID docTypeId) {
    return types
        .findById(docTypeId)
        .orElseThrow(() ->
            new BusinessException(DocumentErrorCode.DOC_TYPE_NOT_FOUND, "Document type not found"));
  }

  boolean isRetentionRestricted(
      EmployeeScopeLookup.EmployeeScope emp, DocumentType type, LocalDate today) {
    return type != null
        && !type.isMandatory()
        && emp.terminated()
        && emp.leavingOn() != null
        && today.isAfter(emp.leavingOn().plusYears(2));
  }

  void requireRetentionAccess(
      CallerAccess caller,
      EmployeeScopeLookup.EmployeeScope emp,
      DocumentType type,
      LocalDate today) {
    if (isRetentionRestricted(emp, type, today) && !caller.canReidentify(emp.companyId())) {
      throw new BusinessException(
          DocumentErrorCode.DOC_RETENTION_RESTRICTED,
          "Non-mandatory documents of employees terminated over 2 years ago require data admin"
              + " access");
    }
  }

  void requireSensitiveIfNeeded(
      CallerAccess caller,
      EmployeeScopeLookup.EmployeeScope emp,
      DocumentType type,
      LocalDate today) {
    boolean allowedByRetentionDataAdmin =
        isRetentionRestricted(emp, type, today) && caller.canReidentify(emp.companyId());
    if (type.isSensitive()
        && !caller.canViewSensitive(emp.companyId())
        && !allowedByRetentionDataAdmin) {
      throw new BusinessException(
          DocumentErrorCode.DOC_SENSITIVE_FORBIDDEN,
          "Missing SENSITIVE:VIEW permission for sensitive document");
    }
  }

  void requireSensitiveIfNeeded(CallerAccess caller, UUID companyId, DocumentType type) {
    if (type.isSensitive() && !caller.canViewSensitive(companyId)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_SENSITIVE_FORBIDDEN,
          "Missing SENSITIVE:VIEW permission for sensitive document");
    }
  }

  void recordAudit(
      CallerAccess caller, UUID companyId, AuditAction action, UUID entityId, List<String> fields) {
    audit.record(
        new AuditEntry(
            companyId,
            new AuditEntry.Actor(caller.accountId(), caller.email()),
            action,
            AUDIT_ENTITY,
            entityId,
            fields));
  }
}
