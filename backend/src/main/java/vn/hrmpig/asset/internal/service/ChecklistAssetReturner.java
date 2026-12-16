package vn.hrmpig.asset.internal.service;

import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import vn.hrmpig.asset.AssetFacade;
import vn.hrmpig.asset.internal.entity.Asset;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetEvent;
import vn.hrmpig.asset.internal.entity.AssetEventAction;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.repository.AssetEventRepository;
import vn.hrmpig.asset.internal.repository.AssetRepository;
import vn.hrmpig.shared.BusinessException;

/** Handles asset returns initiated from offboarding checklists (US-47, BR-31). */
@Component
class ChecklistAssetReturner {

  private final AssetRepository assets;
  private final AssetEventRepository events;
  private final Clock clock;

  ChecklistAssetReturner(AssetRepository assets, AssetEventRepository events, Clock clock) {
    this.assets = assets;
    this.events = events;
    this.clock = clock;
  }

  @Transactional
  AssetFacade.ReturnOutcome returnFromChecklist(AssetFacade.ChecklistReturn command) {
    Asset asset =
        assets
            .findById(command.assetId())
            .orElseThrow(
                () -> new BusinessException(AssetErrorCode.ASSET_NOT_FOUND, "Asset not found"));
    if (!command.companyId().equals(asset.getCompanyId())) {
      throw new BusinessException(AssetErrorCode.ASSET_NOT_FOUND, "Asset not found");
    }
    if (asset.getStatus() != AssetStatus.IN_USE
        || !command.employeeId().equals(asset.getHolderEmployeeId())) {
      return new AssetFacade.ReturnOutcome(false, asset.getCode());
    }
    AssetCondition mapped = mapCondition(command.condition());
    asset.release(AssetRules.returned(asset.getStatus(), mapped));
    Asset saved = assets.save(asset);
    String note = command.note() == null || command.note().isBlank() ? null : command.note().trim();
    events.save(
        new AssetEvent(
            saved,
            AssetEventAction.RETURNED,
            mapped,
            command.date(),
            command.actorAccountId(),
            command.actorEmail(),
            note,
            Instant.now(clock)));
    return new AssetFacade.ReturnOutcome(true, saved.getCode());
  }

  private static AssetCondition mapCondition(AssetFacade.ReturnCondition condition) {
    return switch (condition) {
      case GOOD -> AssetCondition.GOOD;
      case BROKEN -> AssetCondition.BROKEN;
      case LOST -> AssetCondition.LOST;
    };
  }
}
