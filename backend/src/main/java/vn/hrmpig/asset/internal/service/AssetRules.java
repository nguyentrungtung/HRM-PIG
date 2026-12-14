package vn.hrmpig.asset.internal.service;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetStatusChange;
import vn.hrmpig.shared.BusinessException;

/** Status moves of BR-31, without I/O so every move is unit-tested. */
final class AssetRules {

  /** A status change: allowed from these statuses, ends in {@code to}. */
  private record Move(Set<AssetStatus> from, AssetStatus to) {}

  private static final Map<AssetStatusChange, Move> MOVES =
      Map.of(
          AssetStatusChange.MARK_BROKEN,
          new Move(EnumSet.of(AssetStatus.IN_STOCK), AssetStatus.BROKEN),
          AssetStatusChange.MARK_LOST,
          new Move(EnumSet.of(AssetStatus.IN_STOCK), AssetStatus.LOST),
          AssetStatusChange.REPAIRED,
          new Move(EnumSet.of(AssetStatus.BROKEN), AssetStatus.IN_STOCK),
          AssetStatusChange.DISPOSE,
          new Move(EnumSet.of(AssetStatus.IN_STOCK, AssetStatus.BROKEN), AssetStatus.DISPOSED));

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
    Move move = MOVES.get(change);
    if (!move.from().contains(current)) {
      throw new BusinessException(
          AssetErrorCode.ASSET_INVALID_TRANSITION,
          "Cannot apply " + change + " to an asset that is " + current);
    }
    return move.to();
  }
}
