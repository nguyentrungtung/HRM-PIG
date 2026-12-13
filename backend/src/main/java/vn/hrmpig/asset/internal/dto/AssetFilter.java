package vn.hrmpig.asset.internal.dto;

import java.util.List;
import java.util.UUID;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/** Filters of the asset list; null means "any". */
public record AssetFilter(
    UUID typeId,
    AssetStatus status,
    UUID unitId,
    UUID holderEmployeeId,
    String q,
    List<UUID> ids) {

  /**
   * Builds the filter from query parameters.
   *
   * @throws vn.hrmpig.shared.BusinessException COMMON_VALIDATION_FAILED for an unknown status
   */
  public static AssetFilter of(
      UUID typeId, String status, UUID unitId, UUID holderEmployeeId, String q, List<UUID> ids) {
    AssetStatus parsed = null;
    if (status != null && !status.isBlank()) {
      try {
        parsed = AssetStatus.valueOf(status);
      } catch (IllegalArgumentException e) {
        throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "Unknown status " + status);
      }
    }
    return new AssetFilter(typeId, parsed, unitId, holderEmployeeId, q, ids);
  }
}
