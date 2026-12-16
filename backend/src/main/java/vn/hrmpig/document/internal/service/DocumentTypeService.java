package vn.hrmpig.document.internal.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.document.DocumentFacade;
import vn.hrmpig.document.EmployeeScopeLookup;
import vn.hrmpig.document.ExpiringDocumentItem;
import vn.hrmpig.document.ExpiringDocumentsSummary;
import vn.hrmpig.document.internal.dto.DocumentTypeResponse;
import vn.hrmpig.document.internal.entity.DocumentFile;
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
          new DefaultType("CCCD_SCAN", "CCCD/CMND scan", true, true, false),
          new DefaultType("DEGREE", "Bằng cấp", false, false, false),
          new DefaultType("CERTIFICATE", "Chứng chỉ", false, true, false),
          new DefaultType("CONTRACT_SCAN", "Hợp đồng lao động scan", true, true, true),
          new DefaultType("DECISION", "Quyết định nhân sự", false, false, true),
          new DefaultType("HEALTH_CERT", "Giấy khám sức khoẻ", false, true, false));

  private record DefaultType(
      String code, String name, boolean sensitive, boolean requiresExpiry, boolean mandatory) {}

  private final DocumentTypeRepository types;
  private final DocumentFileRepository files;
  private final OrganizationFacade orgs;
  private final CurrentAccess access;
  private final EmployeeScopeLookup employeeScope;

  DocumentTypeService(
      DocumentTypeRepository types,
      DocumentFileRepository files,
      OrganizationFacade orgs,
      CurrentAccess access,
      EmployeeScopeLookup employeeScope) {
    this.types = types;
    this.files = files;
    this.orgs = orgs;
    this.access = access;
    this.employeeScope = employeeScope;
  }

  @Override
  @Transactional(readOnly = true)
  public boolean belongsTo(UUID documentId, UUID employeeId) {
    return files.findById(documentId).map(f -> f.getEmployeeId().equals(employeeId)).orElse(false);
  }

  @Override
  @Transactional(readOnly = true)
  public List<ExpiringDocumentItem> documentsExpiringBetween(
      UUID companyId, LocalDate from, LocalDate to) {
    List<DocumentFile> rows =
        files.findByCompanyIdAndExpiresAtBetweenOrderByExpiresAtAsc(companyId, from, to);
    if (rows.isEmpty()) {
      return List.of();
    }
    Map<UUID, DocumentType> typeMap =
        types.findByCompanyIdOrderByNameAsc(companyId).stream()
            .collect(Collectors.toMap(DocumentType::getId, Function.identity()));
    Map<UUID, EmployeeScopeLookup.EmployeeScope> active =
        employeeScope.findActiveByCompany(companyId);
    List<ExpiringDocumentItem> out = new ArrayList<>(rows.size());
    for (DocumentFile row : rows) {
      EmployeeScopeLookup.EmployeeScope emp = active.get(row.getEmployeeId());
      if (emp == null) {
        continue;
      }
      DocumentType type = typeMap.get(row.getDocTypeId());
      out.add(
          new ExpiringDocumentItem(
              row.getId(),
              row.getEmployeeId(),
              emp.fullName(),
              emp.unitId(),
              emp.accountId(),
              type == null ? "" : type.getName(),
              row.getOriginalName(),
              type != null && type.isSensitive(),
              row.getExpiresAt()));
    }
    return List.copyOf(out);
  }

  @Override
  @Transactional(readOnly = true)
  public ExpiringDocumentsSummary expiringSummary(ExpiringDocumentsSummary.Query query) {
    CallerAccess caller = access.get().orElse(null);
    if (caller == null || query.companyIds() == null || query.companyIds().isEmpty()) {
      return new ExpiringDocumentsSummary(false, 0, List.of());
    }
    Set<UUID> permitted = new LinkedHashSet<>();
    for (UUID cid : query.companyIds()) {
      if (caller.can(cid, Feature.DOCUMENTS, Action.VIEW)) {
        permitted.add(cid);
      }
    }
    if (permitted.isEmpty()) {
      return new ExpiringDocumentsSummary(false, 0, List.of());
    }
    List<DocumentFile> rows =
        files.findByCompanyIdInAndExpiresAtBetweenOrderByExpiresAtAsc(
            permitted, query.from(), query.to());
    if (rows.isEmpty()) {
      return new ExpiringDocumentsSummary(true, 0, List.of());
    }
    return buildExpiringSummary(rows, permitted, query, caller);
  }

  private ExpiringDocumentsSummary buildExpiringSummary(
      List<DocumentFile> rows,
      Set<UUID> permitted,
      ExpiringDocumentsSummary.Query query,
      CallerAccess caller) {
    Map<UUID, DocumentType> typeMap =
        types.findByCompanyIdIn(permitted).stream()
            .collect(Collectors.toMap(DocumentType::getId, Function.identity(), (a, b) -> a));
    Map<UUID, EmployeeScopeLookup.EmployeeScope> empMap = new HashMap<>();
    for (UUID cid : permitted) {
      empMap.putAll(employeeScope.findActiveByCompany(cid));
    }
    int limit = Math.max(1, query.limit());
    Set<UUID> unitFilter = query.unitFilter();
    long totalCount = 0;
    List<ExpiringDocumentsSummary.Item> items = new ArrayList<>();
    for (DocumentFile row : rows) {
      EmployeeScopeLookup.EmployeeScope emp = empMap.get(row.getEmployeeId());
      if (!isVisibleEmployee(emp, caller, unitFilter)) {
        continue;
      }
      totalCount++;
      if (items.size() < limit) {
        items.add(toSummaryItem(row, typeMap.get(row.getDocTypeId()), emp, caller));
      }
    }
    return new ExpiringDocumentsSummary(true, totalCount, List.copyOf(items));
  }

  private static boolean isVisibleEmployee(
      EmployeeScopeLookup.EmployeeScope emp, CallerAccess caller, Set<UUID> unitFilter) {
    if (emp == null || !caller.reaches(emp.companyId(), emp.unitId(), emp.accountId())) {
      return false;
    }
    return unitFilter == null || unitFilter.isEmpty() || unitFilter.contains(emp.unitId());
  }

  private static ExpiringDocumentsSummary.Item toSummaryItem(
      DocumentFile row,
      DocumentType type,
      EmployeeScopeLookup.EmployeeScope emp,
      CallerAccess caller) {
    boolean sensitive = type != null && type.isSensitive();
    boolean canAccess = !sensitive || caller.canViewSensitive(row.getCompanyId());
    String docName = canAccess ? row.getOriginalName() : "Đã ẩn (dữ liệu nhạy cảm)";
    return new ExpiringDocumentsSummary.Item(
        new ExpiringDocumentItem(
            row.getId(),
            row.getEmployeeId(),
            emp.fullName(),
            emp.unitId(),
            emp.accountId(),
            type == null ? "" : type.getName(),
            docName,
            sensitive,
            row.getExpiresAt()),
        canAccess);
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
              groupId,
              companyId,
              d.code(),
              d.name(),
              d.sensitive(),
              d.requiresExpiry(),
              d.mandatory()));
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
      UUID companyId,
      String code,
      String name,
      boolean sensitive,
      boolean requiresExpiry,
      boolean mandatory) {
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
                groupId,
                companyId,
                normalizedCode,
                name.trim(),
                sensitive,
                requiresExpiry,
                mandatory));
    return toResponse(saved);
  }

  /** Updates a document type's metadata, mandatory flag, and active flag. */
  @Transactional
  public DocumentTypeResponse update(
      UUID id,
      String name,
      boolean sensitive,
      boolean requiresExpiry,
      boolean active,
      Boolean mandatory) {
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
    if (mandatory != null) {
      type.setMandatory(mandatory);
    }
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
        type.isMandatory(),
        type.isActive());
  }
}
