package vn.hrmpig.asset.internal.service;

import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetStatusChange;
import vn.hrmpig.shared.BusinessException;

/** Status moves of BR-31, without I/O so every move is unit-tested. */
final class AssetRules {

  private AssetRules() {}

  /** Status after giving the asset to a holder or a location: only from In stock. */
  static AssetStatus assign(AssetStatus current) {
    if (current != AssetStatus.IN_STOCK) {
      throw new BusinessException(
          AssetErrorCode.ASSET_NOT_IN_STOCK, "Only an asset in stock can be assigned");
    }
    return AssetStatus.IN_USE;
  }

  /** Status after taking the asset back in {@code condition}: only from In use. */
  static AssetStatus returned(AssetStatus current, AssetCondition condition) {
    if (current != AssetStatus.IN_USE) {
      throw new BusinessException(
          AssetErrorCode.ASSET_NOT_IN_USE, "Only an asset in use can be taken back");
    }
    return switch (condition) {
      case GOOD -> AssetStatus.IN_STOCK;
      case BROKEN -> AssetStatus.BROKEN;
      case LOST -> AssetStatus.LOST;
    };
  }

  /** Status after {@code change}; {@code held} = someone holds it or it sits at a location. */
  static AssetStatus change(AssetStatus current, boolean held, AssetStatusChange change) {
    if (change == AssetStatusChange.DISPOSE && held) {
      throw new BusinessException(
          AssetErrorCode.ASSET_HELD, "Take the asset back before disposing of it");
    }
    AssetStatus next =
        switch (change) {
          case MARK_BROKEN -> current == AssetStatus.IN_STOCK ? AssetStatus.BROKEN : null;
          case MARK_LOST -> current == AssetStatus.IN_STOCK ? AssetStatus.LOST : null;
          case REPAIRED -> current == AssetStatus.BROKEN ? AssetStatus.IN_STOCK : null;
          case DISPOSE ->
              current == AssetStatus.IN_STOCK || current == AssetStatus.BROKEN
                  ? AssetStatus.DISPOSED
                  : null;
        };
    if (next == null) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_TRANSITION,
          "Cannot apply " + change + " to an asset that is " + current);
    }
    return next;
  }
}
