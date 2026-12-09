package vn.hrmpig;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** ADR-0002: module boundaries listed in .agent/rules/project/modules.md are enforced here. */
class ModularityTest {

  @Test
  void verifiesModuleStructure() {
    ApplicationModules.of(HrmApplication.class).verify();
  }
}
