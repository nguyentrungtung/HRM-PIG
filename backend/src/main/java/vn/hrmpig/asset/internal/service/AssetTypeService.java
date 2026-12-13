package vn.hrmpig.asset.internal.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.internal.dto.AssetTypeRequest;
import vn.hrmpig.asset.internal.dto.AssetTypeResponse;
import vn.hrmpig.asset.internal.entity.AssetType;
import vn.hrmpig.asset.internal.repository.AssetTypeRepository;
import vn.hrmpig.identity.Action;
import vn.hrmpig.organization.OrganizationFacade;
import vn.hrmpig.shared.BusinessException;

/** Asset types of a company and their code prefixes (BR-31). */
@Service
public class AssetTypeService {

  private final AssetTypeRepository types;
  private final AssetGuard guard;
  private final OrganizationFacade orgs;

  AssetTypeService(AssetTypeRepository types, AssetGuard guard, OrganizationFacade orgs) {
    this.types = types;
    this.guard = guard;
    this.orgs = orgs;
  }

  /** Types of a company by name. */
  @Transactional(readOnly = true)
  public List<AssetTypeResponse> list(UUID companyId, boolean includeInactive) {
    guard.require(companyId, Action.VIEW);
    List<AssetType> rows =
        includeInactive
            ? types.findByCompanyIdOrderByNameAsc(companyId)
            : types.findByCompanyIdAndActiveTrueOrderByNameAsc(companyId);
    return rows.stream().map(AssetTypeService::toResponse).toList();
  }

  /** Adds a type; the prefix is unique in the company. */
  @Transactional
  public AssetTypeResponse create(UUID companyId, AssetTypeRequest request) {
    guard.require(companyId, Action.CREATE);
    if (!orgs.companyVisible(companyId)) {
      throw new BusinessException(AssetErrorCode.ASSET_TYPE_NOT_FOUND, "Company not found");
    }
    if (types.existsByCompanyIdAndCodePrefix(companyId, request.codePrefix())) {
      throw new BusinessException(
          AssetErrorCode.ASSET_TYPE_PREFIX_TAKEN, "Another asset type uses this prefix");
    }
    AssetType saved =
        types.save(
            new AssetType(
                orgs.groupId(), companyId, request.name().trim(), request.codePrefix()));
    return toResponse(saved);
  }

  /** Renames, re-prefixes or (de)activates a type; codes already given do not change. */
  @Transactional
  public AssetTypeResponse update(UUID id, AssetTypeRequest request) {
    AssetType type =
        types
            .findById(id)
            .orElseThrow(
                () ->
                    new BusinessException(
                        AssetErrorCode.ASSET_TYPE_NOT_FOUND, "Asset type not found"));
    guard.require(type.getCompanyId(), Action.UPDATE);
    if (types.existsByCompanyIdAndCodePrefixAndIdNot(
        type.getCompanyId(), request.codePrefix(), id)) {
      throw new BusinessException(
          AssetErrorCode.ASSET_TYPE_PREFIX_TAKEN, "Another asset type uses this prefix");
    }
    type.setName(request.name().trim());
    type.setCodePrefix(request.codePrefix());
    if (request.active() != null) {
      type.setActive(request.active());
    }
    return toResponse(types.save(type));
  }

  static AssetTypeResponse toResponse(AssetType type) {
    return new AssetTypeResponse(
        type.getId(), type.getCompanyId(), type.getName(), type.getCodePrefix(), type.isActive());
  }
}
