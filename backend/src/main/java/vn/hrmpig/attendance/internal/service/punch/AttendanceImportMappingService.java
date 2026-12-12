package vn.hrmpig.attendance.internal.service.punch;

import java.util.List;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.ImportMappingRequest;
import vn.hrmpig.attendance.internal.dto.ImportMappingResponse;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping;
import vn.hrmpig.attendance.internal.entity.AttendanceImportMapping.ImportMappingSpec;
import vn.hrmpig.attendance.internal.repository.AttendanceImportMappingRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Manages reusable timekeeper column-mapping templates per company (US-21). */
@Service
public class AttendanceImportMappingService {

  private final AttendanceImportMappingRepository mappings;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;

  AttendanceImportMappingService(
      AttendanceImportMappingRepository mappings,
      OrganizationFacade organization,
      AttendanceGuard guard) {
    this.mappings = mappings;
    this.organization = organization;
    this.guard = guard;
  }

  /** Lists all import mappings of {@code companyId}. */
  @Transactional(readOnly = true)
  public List<ImportMappingResponse> list(UUID companyId) {
    guard.checkView(companyId);
    return mappings.findByCompanyIdOrderByNameAsc(companyId).stream()
        .map(AttendanceImportMappingService::toResponse)
        .toList();
  }

  /** Creates a new import mapping in {@code companyId}. */
  @Transactional
  public ImportMappingResponse create(UUID companyId, ImportMappingRequest request) {
    guard.checkManage(companyId);
    ImportMappingSpec spec = validateAndNormalize(request);
    AttendanceImportMapping entity =
        new AttendanceImportMapping(organization.groupId(), companyId, spec);
    return save(entity);
  }

  /** Updates an existing import mapping. */
  @Transactional
  public ImportMappingResponse update(UUID id, ImportMappingRequest request) {
    AttendanceImportMapping entity =
        mappings
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    guard.checkManage(entity.getCompanyId());
    StaleEdits.check(request.version(), entity.getVersion());
    entity.apply(validateAndNormalize(request));
    return save(entity);
  }

  /** Deletes an import mapping by id. */
  @Transactional
  public void delete(UUID id) {
    AttendanceImportMapping entity =
        mappings
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    guard.checkDelete(entity.getCompanyId());
    mappings.delete(entity);
  }

  private ImportMappingResponse save(AttendanceImportMapping entity) {
    try {
      return toResponse(mappings.saveAndFlush(entity));
    } catch (DataIntegrityViolationException ex) {
      throw new BusinessException(
          AttendanceErrorCode.DUPLICATE_MAPPING_NAME,
          "Another import mapping in this company already uses this name");
    }
  }

  private static ImportMappingSpec validateAndNormalize(ImportMappingRequest req) {
    String mode = req.timeMode().strip();
    if ("SINGLE".equals(mode)) {
      requireNonBlank(req.datetimeColumn(), "datetimeColumn is required when timeMode is SINGLE");
    } else {
      requireNonBlank(req.dateColumn(), "dateColumn is required when timeMode is SPLIT");
      requireNonBlank(req.timeColumn(), "timeColumn is required when timeMode is SPLIT");
    }
    return new ImportMappingSpec(
        req.name().strip(),
        req.attendanceCodeColumn().strip(),
        mode,
        trimOrNull(req.datetimeColumn()),
        trimOrNull(req.datetimeFormat()),
        trimOrNull(req.dateColumn()),
        trimOrNull(req.timeColumn()),
        trimOrNull(req.dateFormat()),
        trimOrNull(req.timeFormat()),
        req.headerRow() == null ? 1 : req.headerRow());
  }

  private static void requireNonBlank(String value, String message) {
    if (value == null || value.isBlank()) {
      throw new BusinessException(AttendanceErrorCode.INVALID_IMPORT_MAPPING, message);
    }
  }

  private static String trimOrNull(String value) {
    return value == null || value.isBlank() ? null : value.strip();
  }

  private static ImportMappingResponse toResponse(AttendanceImportMapping m) {
    return new ImportMappingResponse(
        m.getId(),
        m.getCompanyId(),
        m.getName(),
        m.getAttendanceCodeColumn(),
        m.getTimeMode(),
        m.getDatetimeColumn(),
        m.getDatetimeFormat(),
        m.getDateColumn(),
        m.getTimeColumn(),
        m.getDateFormat(),
        m.getTimeFormat(),
        m.getHeaderRow(),
        m.getVersion());
  }
}
