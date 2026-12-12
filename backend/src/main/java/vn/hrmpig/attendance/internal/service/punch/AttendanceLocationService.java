package vn.hrmpig.attendance.internal.service.punch;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.attendance.internal.dto.AttendanceLocationRequest;
import vn.hrmpig.attendance.internal.dto.AttendanceLocationResponse;
import vn.hrmpig.attendance.internal.entity.AttendanceLocation;
import vn.hrmpig.attendance.internal.repository.AttendanceLocationRepository;
import vn.hrmpig.attendance.internal.service.AttendanceErrorCode;
import vn.hrmpig.attendance.internal.service.AttendanceGuard;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.organization.UnitLink;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;
import vn.hrmpig.shared.StaleEdits;

/** Manages allowed IP CIDRs and GPS geofences per unit/branch (US-20, BR-18). */
@Service
public class AttendanceLocationService {

  private final AttendanceLocationRepository locations;
  private final OrganizationFacade organization;
  private final AttendanceGuard guard;

  AttendanceLocationService(
      AttendanceLocationRepository locations,
      OrganizationFacade organization,
      AttendanceGuard guard) {
    this.locations = locations;
    this.organization = organization;
    this.guard = guard;
  }

  /** Lists all unit/branch attendance locations of {@code companyId}. */
  @Transactional(readOnly = true)
  public List<AttendanceLocationResponse> list(UUID companyId) {
    guard.checkView(companyId);
    return locations.findByCompanyIdOrderByCreatedAtAsc(companyId).stream()
        .map(AttendanceLocationService::toResponse)
        .toList();
  }

  /** Creates or updates the attendance location config for {@code unitId} in {@code companyId}. */
  @Transactional
  public AttendanceLocationResponse upsert(
      UUID companyId, UUID unitId, AttendanceLocationRequest request) {
    guard.checkManage(companyId);
    UUID actualCompany =
        organization
            .unitCompanyId(unitId)
            .orElseThrow(
                () ->
                    new BusinessException(
                        AttendanceErrorCode.INVALID_UNIT, "Unit not found in company"));
    if (!actualCompany.equals(companyId)) {
      throw new BusinessException(
          AttendanceErrorCode.INVALID_UNIT, "Unit does not belong to company");
    }

    List<String> normalizedCidrs =
        LocationMatcher.validate(
            request.allowedCidrs(),
            request.latitude(),
            request.longitude(),
            request.radiusMeters());

    AttendanceLocation entity =
        locations
            .findByUnitId(unitId)
            .orElseGet(() -> new AttendanceLocation(organization.groupId(), companyId, unitId));
    if (entity.getId() != null && request.version() != null) {
      StaleEdits.check(request.version(), entity.getVersion());
    }
    entity.update(
        normalizedCidrs, request.latitude(), request.longitude(), request.radiusMeters());
    return toResponse(locations.saveAndFlush(entity));
  }

  /** Deletes an attendance location config by id. */
  @Transactional
  public void delete(UUID id) {
    AttendanceLocation entity =
        locations
            .findById(id)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND));
    guard.checkDelete(entity.getCompanyId());
    locations.delete(entity);
  }

  /** Resolves the effective location config for {@code unitId} (self > nearest ancestor). */
  @Transactional(readOnly = true)
  public Optional<LocationSpec> resolveEffective(UUID unitId) {
    List<UnitLink> ancestry = organization.unitAncestry(unitId);
    if (ancestry.isEmpty()) {
      return Optional.empty();
    }
    List<UUID> unitIds = ancestry.stream().map(UnitLink::unitId).toList();
    Map<UUID, AttendanceLocation> byUnit =
        locations.findByUnitIdIn(unitIds).stream()
            .collect(Collectors.toMap(AttendanceLocation::getUnitId, Function.identity()));
    for (UnitLink link : ancestry) {
      AttendanceLocation found = byUnit.get(link.unitId());
      if (found != null) {
        return Optional.of(
            new LocationSpec(
                found.getAllowedCidrs(),
                found.getLatitude(),
                found.getLongitude(),
                found.getRadiusMeters()));
      }
    }
    return Optional.empty();
  }

  private static AttendanceLocationResponse toResponse(AttendanceLocation loc) {
    return new AttendanceLocationResponse(
        loc.getId(),
        loc.getCompanyId(),
        loc.getUnitId(),
        loc.getAllowedCidrs(),
        loc.getLatitude(),
        loc.getLongitude(),
        loc.getRadiusMeters(),
        loc.getVersion());
  }
}
