package vn.hrmpig.asset.internal.service;

import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;
import vn.hrmpig.identity.Action;
import vn.hrmpig.identity.CallerAccess;
import vn.hrmpig.identity.CurrentAccess;
import vn.hrmpig.identity.Feature;

/** Rights on assets: ASSETS actions per company (BR-02), never crossing companies. */
@Component
class AssetGuard {

  private final CurrentAccess access;

  AssetGuard(CurrentAccess access) {
    this.access = access;
  }

  CallerAccess caller() {
    return access.get().orElseThrow(() -> new AccessDeniedException("Authentication required"));
  }

  CallerAccess require(UUID companyId, Action action) {
    CallerAccess caller = caller();
    if (!caller.can(companyId, Feature.ASSETS, action)) {
      throw new AccessDeniedException("Missing ASSETS:" + action);
    }
    return caller;
  }

  boolean can(UUID companyId, Action action) {
    return caller().can(companyId, Feature.ASSETS, action);
  }
}
