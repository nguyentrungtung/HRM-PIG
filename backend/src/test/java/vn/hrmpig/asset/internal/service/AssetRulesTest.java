package vn.hrmpig.asset.internal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import vn.hrmpig.asset.internal.entity.AssetCondition;
import vn.hrmpig.asset.internal.entity.AssetStatus;
import vn.hrmpig.asset.internal.entity.AssetStatusChange;
import vn.hrmpig.shared.BusinessException;

/** BR-31 status moves (TASK-060 TC-03, TC-08, TC-17). */
class AssetRulesTest {

  @Test
  void assignRequiresInStock() {
    assertThat(AssetRules.assign(AssetStatus.IN_STOCK)).isEqualTo(AssetStatus.IN_USE);
    for (AssetStatus other : EnumSet.complementOf(EnumSet.of(AssetStatus.IN_STOCK))) {
      assertThatThrownBy(() -> AssetRules.assign(other))
          .isInstanceOf(BusinessException.class)
          .hasFieldOrPropertyWithValue("errorCode", AssetErrorCode.ASSET_NOT_IN_STOCK);
    }
  }

  @Test
  void returnFollowsCondition() {
    assertThat(AssetRules.returned(AssetStatus.IN_USE, AssetCondition.GOOD))
        .isEqualTo(AssetStatus.IN_STOCK);
    assertThat(AssetRules.returned(AssetStatus.IN_USE, AssetCondition.BROKEN))
        .isEqualTo(AssetStatus.BROKEN);
    assertThat(AssetRules.returned(AssetStatus.IN_USE, AssetCondition.LOST))
        .isEqualTo(AssetStatus.LOST);
  }

  @ParameterizedTest
  @EnumSource(
      value = AssetStatus.class,
      names = {"IN_USE"},
      mode = EnumSource.Mode.EXCLUDE)
  void returnRequiresInUse(AssetStatus status) {
    assertThatThrownBy(() -> AssetRules.returned(status, AssetCondition.GOOD))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("errorCode", AssetErrorCode.ASSET_NOT_IN_USE);
  }

  @Test
  void disposeRequiresNoHolder() {
    assertThatThrownBy(
            () -> AssetRules.change(AssetStatus.IN_USE, true, AssetStatusChange.DISPOSE))
        .isInstanceOf(BusinessException.class)
        .hasFieldOrPropertyWithValue("errorCode", AssetErrorCode.ASSET_HELD);
    assertThat(AssetRules.change(AssetStatus.IN_STOCK, false, AssetStatusChange.DISPOSE))
        .isEqualTo(AssetStatus.DISPOSED);
    assertThat(AssetRules.change(AssetStatus.BROKEN, false, AssetStatusChange.DISPOSE))
        .isEqualTo(AssetStatus.DISPOSED);
  }

  @Test
  void transitionsFollowBr31() {
    record Move(AssetStatus from, AssetStatusChange change, AssetStatus to) {}
    Set<Move> allowed =
        Set.of(
            new Move(AssetStatus.IN_STOCK, AssetStatusChange.MARK_BROKEN, AssetStatus.BROKEN),
            new Move(AssetStatus.IN_STOCK, AssetStatusChange.MARK_LOST, AssetStatus.LOST),
            new Move(AssetStatus.BROKEN, AssetStatusChange.REPAIRED, AssetStatus.IN_STOCK),
            new Move(AssetStatus.IN_STOCK, AssetStatusChange.DISPOSE, AssetStatus.DISPOSED),
            new Move(AssetStatus.BROKEN, AssetStatusChange.DISPOSE, AssetStatus.DISPOSED));
    for (AssetStatus from : AssetStatus.values()) {
      for (AssetStatusChange change : AssetStatusChange.values()) {
        boolean held = from == AssetStatus.IN_USE;
        Move expected =
            allowed.stream()
                .filter(m -> m.from() == from && m.change() == change)
                .findFirst()
                .orElse(null);
        if (expected != null) {
          assertThat(AssetRules.change(from, held, change)).isEqualTo(expected.to());
        } else {
          assertThatThrownBy(() -> AssetRules.change(from, held, change))
              .as("%s %s", from, change)
              .isInstanceOf(BusinessException.class);
        }
      }
    }
  }
}
