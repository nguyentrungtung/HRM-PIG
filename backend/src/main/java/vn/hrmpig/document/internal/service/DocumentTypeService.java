package vn.hrmpig.document.internal.service;

import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.internal.dto.DocumentTypeResponse;
import vn.hrmpig.document.internal.entity.DocumentType;
import vn.hrmpig.document.internal.repository.DocumentFileRepository;
import vn.hrmpig.document.internal.repository.DocumentTypeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Manages company document types and implements {@link DocumentFacade}. */
@Service
public class DocumentTypeService implements DocumentFacade {

  private static final List<DefaultType> DEFAULTS =
      List.of(
          new DefaultType("CCCD_SCAN", "CCCD/CMND scan", true, true),
          new DefaultType("DEGREE", "Bằng cấp", false, false),
          new DefaultType("CERTIFICATE", "Chứng chỉ", false, true),
          new DefaultType("CONTRACT_SCAN", "Hợp đồng lao động scan", true, true),
          new DefaultType("DECISION", "Quyết định nhân sự", false, false),
          new DefaultType("HEALTH_CERT", "Giấy khám sức khoẻ", false, true));

  private record DefaultType(String code, String name, boolean sensitive, boolean requiresExpiry) {}

  private final DocumentTypeRepository types;
  private final DocumentFileRepository files;
  private final OrganizationFacade orgs;
  private final CurrentAccess access;

  DocumentTypeService(
      DocumentTypeRepository types,
      DocumentFileRepository files,
      OrganizationFacade orgs,
      CurrentAccess access) {
    this.types = types;
    this.files = files;
    this.orgs = orgs;
    this.access = access;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean belongsTo(UUID documentId, UUID employeeId) {
    return files.findById(documentId).map(f -> f.getEmployeeId().equals(employeeId)).orElse(false);
  }

  @Override
  @Transactional
  public void ensureDefaultTypes(UUID groupId, UUID companyId) {
    if (types.existsByCompanyId(companyId)) {
      return;
    }
    for (DefaultType d : DEFAULTS) {
      types.save(
          new DocumentType(
              groupId, companyId, d.code(), d.name(), d.sensitive(), d.requiresExpiry()));
    }
  }

  /** Lists document types for a company. */
  @Transactional
  public List<DocumentTypeResponse> list(UUID companyId, boolean includeInactive) {
    requirePermission(companyId, Action.VIEW);
    UUID groupId = orgs.groupId();
    ensureDefaultTypes(groupId, companyId);
    List<DocumentType> rows =
        includeInactive
            ? types.findByCompanyIdOrderByNameAsc(companyId)
            : types.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId);
    return rows.stream().map(DocumentTypeService::toResponse).toList();
  }

  /** Creates a custom document type for a company. */
  @Transactional
  public DocumentTypeResponse create(
      UUID companyId, String code, String name, boolean sensitive, boolean requiresExpiry) {
    requirePermission(companyId, Action.UPDATE);
    UUID groupId = orgs.groupId();
    ensureDefaultTypes(groupId, companyId);
    String normalizedCode = code.trim().toUpperCase(Locale.ROOT);
    if (types.findByCompanyIdAndCode(companyId, normalizedCode).isPresent()) {
      throw new BusinessException(
          DocumentErrorCode.DOC_TYPE_CODE_TAKEN, "Document type code already exists");
    }
    DocumentType saved =
        types.save(
            new DocumentType(
                groupId, companyId, normalizedCode, name.trim(), sensitive, requiresExpiry));
    return toResponse(saved);
  }

  /** Updates a document type's metadata and active flag. */
  @Transactional
  public DocumentTypeResponse update(
      UUID id, String name, boolean sensitive, boolean requiresExpiry, boolean active) {
    DocumentType type =
        types
            .findById(id)
            .orElseThrow(() ->
                new BusinessException(
                    DocumentErrorCode.DOC_TYPE_NOT_FOUND, "Document type not found"));
    requirePermission(type.getCompanyId(), Action.UPDATE);
    type.setName(name.trim());
    type.setSensitive(sensitive);
    type.setRequiresExpiry(requiresExpiry);
    type.setActive(active);
    return toResponse(types.save(type));
  }

  /** Deletes an unused document type. */
  @Transactional
  public void delete(UUID id) {
    DocumentType type =
        types
            .findById(id)
            .orElseThrow(() ->
                new BusinessException(
                    DocumentErrorCode.DOC_TYPE_NOT_FOUND, "Document type not found"));
    requirePermission(type.getCompanyId(), Action.DELETE);
    if (files.existsByDocTypeId(id)) {
      throw new BusinessException(
          DocumentErrorCode.DOC_TYPE_IN_USE,
          "Document type has existing files; deactivate instead");
    }
    types.delete(type);
  }

  private void requirePermission(UUID companyId, Action action) {
    CallerAccess caller =
        access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
    if (!caller.can(companyId, Feature.DOCUMENTS, action)) {
      throw new AccessDeniedException("Missing DOCUMENTS:" + action);
    }
  }

  private static DocumentTypeResponse toResponse(DocumentType type) {
    return new DocumentTypeResponse(
        type.getId(),
        type.getCompanyId(),
        type.getCode(),
        type.getName(),
        type.isSensitive(),
        type.isRequiresExpiry(),
        type.isActive());
  }
}
