package vn.hrmpig.organization.internal.service.tree;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;

/** TC-10: path of a child and descendant detection (root, self, deep child, sibling prefix). */
class UnitPathsTest {

  private static final UUID ROOT = UUID.fromString("00000000-0000-0000-0000-000000000001");
  private static final UUID CHILD = UUID.fromString("00000000-0000-0000-0000-000000000002");

  @Test
  void computesPathsAndDetectsDescendants() {
    String root = UnitPaths.child(null, ROOT);
    String child = UnitPaths.child(root, CHILD);
    String deep = UnitPaths.child(child, UUID.randomUUID());
    String sibling = UnitPaths.child(null, CHILD);

    assertThat(root).isEqualTo("/" + ROOT + "/");
    assertThat(child).isEqualTo(root + CHILD + "/");
    assertThat(UnitPaths.isSelfOrDescendant(root, root)).isTrue();
    assertThat(UnitPaths.isSelfOrDescendant(deep, root)).isTrue();
    assertThat(UnitPaths.isSelfOrDescendant(root, child)).isFalse();
    assertThat(UnitPaths.isSelfOrDescendant(sibling, root)).isFalse();
  }
}
