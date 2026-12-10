package vn.hrmpig.organization.internal.service;

import vn.hrmpig.shared.BusinessException;
import vn.hrmpig.shared.CommonErrorCode;

/**
 * An update carries the version the editor saw; a form opened before someone else saved is refused
 * instead of silently overwriting their change (TASK-049 AC1–AC3). {@code @Version} still guards
 * transactions that overlap.
 */
final class StaleEdits {

  private StaleEdits() {}

  /** 400 without a version, 409 when it is not the current one. */
  static void check(Long seen, long current) {
    if (seen == null) {
      throw new BusinessException(CommonErrorCode.VALIDATION_FAILED, "version is required");
    }
    if (seen != current) {
      throw new BusinessException(
          CommonErrorCode.CONFLICT, "The data was changed by someone else; reload and retry");
    }
  }
}
